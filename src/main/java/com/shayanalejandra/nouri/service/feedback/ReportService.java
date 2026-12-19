package com.shayanalejandra.nouri.service.feedback;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.dto.report.FlaggedRestaurantResponse;
import com.shayanalejandra.nouri.dto.report.ReportRequest;
import com.shayanalejandra.nouri.dto.report.ReportResponse;
import com.shayanalejandra.nouri.entity.feedback.Report;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.entity.notification.Notification.NotificationType;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget.TargetType;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.entity.restaurant.Restaurant;
import com.shayanalejandra.nouri.exception.BadRequestException;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.feedback.ReportRepository;
import com.shayanalejandra.nouri.repository.identity.UserRepository;
import com.shayanalejandra.nouri.repository.order.TransactionRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;
import com.shayanalejandra.nouri.security.Ownership;
import com.shayanalejandra.nouri.service.notification.NotificationService;

import lombok.RequiredArgsConstructor;

/**
 * Reports: clients report a picked-up order (so the branch it came from), once per order, like reviews.
 * Once a restaurant has open reports from more than FLAG_ABOVE different clients, it's flagged to the admins.
 * Admins don't handle reports one by one: their only action is suspending the restaurant
 * (RestaurantService.suspendRestaurant), which resolves its reports, so the count starts again if it's approved later.
 * Deidentified: nothing here says who sent a report. The logs don't either: RequestLoggingFilter hides
 * the caller on /api/reports, so don't log the client here.
 */
@Service
@RequiredArgsConstructor
public class ReportService {

    /** A restaurant is flagged when it has open reports from more than this many different clients. */
    static final int FLAG_ABOVE = 3;

    private final ReportRepository reportRepository;
    private final RestaurantRepository restaurantRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    //Only read, to find the restaurants a client ordered from (same reason as in ReviewService)
    private final TransactionRepository transactionRepository;

    /**
     * Client: reports one of its picked-up orders (same rule as ReviewService.createReview).
     * Fails if the category is NO_SHOW (400: that one is for restaurants), the transaction doesn't exist (404),
     * isn't the client's (403), wasn't picked up (409), its restaurant isn't APPROVED anymore (404)
     * or it was already reported (409)
     */
    public void createReport(String clientId, ReportRequest request) {
        if (request.category() == Report.ReportTypes.NO_SHOW) {
            throw new BadRequestException("NO_SHOW is reported by restaurants, not clients");
        }

        Transaction transaction = transactionRepository.findById(request.transactionId())
                .orElseThrow(() -> new NotFoundException("Transaction not found"));

        Ownership.requireClient(transaction.getClientId(), clientId, "transaction");

        //Only an order the client actually received can be reported (the branch is open until pickupEnd)
        if (transaction.getStatus() != Transaction.TransactionStatus.PICKED_UP) {
            throw new ConflictException("Only picked-up orders can be reported");
        }

        Restaurant restaurant = restaurantRepository.findById(transaction.getRestaurantId())
                .filter(found -> found.getStatus() == Restaurant.RestaurantStatus.APPROVED)
                .orElseThrow(() -> new NotFoundException("Restaurant not found"));

        Report report = new Report();
        report.setRestaurantId(restaurant.getId());
        report.setBranchId(transaction.getBranchId()); //copied from the transaction, never sent by the client
        report.setReporterKey(ReportRepository.idFor(clientId, restaurant.getId()));
        report.setCategory(request.category());
        report.setDescription(request.description());
        //status stays OPEN (the entity's default)

        //create() refuses to overwrite an existing document -> DocumentAlreadyExistsException -> 409 (same as reviews)
        try {
            reportRepository.create(ReportRepository.idFor(clientId, transaction.getId()), report);
        } catch (DocumentAlreadyExistsException e) {
            throw new ConflictException("This order has already been reported");
        }

        notifyAdminsIfFlagged(restaurant);
    }

    /**
     * Client: ids of its picked-up orders that it already reported, so the app can hide "Report" on them.
     * Still deidentified: reports hold no client or order id, so each one is found by its idFor fingerprint.
     */
    public List<String> getMyReportedTransactionIds(String clientId) {
        return transactionRepository.findAllByClientId(clientId).stream()
                .filter(transaction -> transaction.getStatus() == Transaction.TransactionStatus.PICKED_UP)
                .map(Transaction::getId)
                .filter(transactionId -> reportRepository.existsById(ReportRepository.idFor(clientId, transactionId)))
                .toList();
    }

    /** Admin: the APPROVED restaurants with more than FLAG_ABOVE open reports, most reported first. */
    public List<FlaggedRestaurantResponse> getFlaggedRestaurants() {
        Map<String, List<Report>> flagged = reportRepository.findAllOpen().stream()
                .collect(Collectors.groupingBy(Report::getRestaurantId));
        flagged.values().removeIf(reports -> reporterCount(reports) <= FLAG_ABOVE);

        return restaurantRepository.findAllByIds(flagged.keySet()).values().stream()
                .filter(restaurant -> restaurant.getStatus() == Restaurant.RestaurantStatus.APPROVED)
                .map(restaurant -> FlaggedRestaurantResponse.from(restaurant, flagged.get(restaurant.getId())))
                .sorted(Comparator.comparingInt(FlaggedRestaurantResponse::reportCount).reversed())
                .toList();
    }

    /**
     * Admin: every report, OPEN and RESOLVED, newest first, each with its restaurant's name.
     * Flagging still only happens in getFlaggedRestaurants: this list is for reading.
     */
    public List<ReportResponse> getAllReports() {
        List<Report> reports = reportRepository.findAll();
        Map<String, Restaurant> restaurants = restaurantRepository.findAllByIds(
                reports.stream().map(Report::getRestaurantId).toList());

        return reports.stream()
                .sorted(Comparator.comparing(Report::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(report -> ReportResponse.from(report, restaurants.get(report.getRestaurantId())))
                .toList();
    }

    /** Used by RestaurantService when an admin suspends the restaurant. */
    public void resolveReports(String restaurantId) {
        reportRepository.resolveAllByRestaurantId(restaurantId);
    }

    /**
     * Help function: how many different clients sent these reports (a client can report several orders).
     * A report without a reporterKey (sent before it existed, one per client and restaurant then) counts as one client.
     */
    static long reporterCount(List<Report> reports) {
        long withoutKey = reports.stream().filter(report -> report.getReporterKey() == null).count();
        long distinctKeys = reports.stream().map(Report::getReporterKey).filter(Objects::nonNull).distinct().count();
        return withoutKey + distinctKeys;
    }

    /**
     * Help function: tells every admin, once per time the restaurant gets flagged. The event key is the date of its
     * oldest open report: the same for the 4th, 5th, 6th... report, but a new one after a suspension
     */
    private void notifyAdminsIfFlagged(Restaurant restaurant) {
        List<Report> open = reportRepository.findAllOpenByRestaurantId(restaurant.getId());
        if (reporterCount(open) <= FLAG_ABOVE) {
            return;
        }
        long oldest = open.stream()
                .map(Report::getCreatedAt)
                .filter(Objects::nonNull)
                .mapToLong(Timestamp::getSeconds)
                .min().orElse(0);

        for (User admin : userRepository.findAllByRole(User.UserRole.ADMIN)) {
            notificationService.notifyOnce(restaurant.getId() + "_" + oldest, admin.getId(),
                    NotificationType.RESTAURANT_FLAGGED, "Restaurant flagged",
                    restaurant.getName() + " has more than " + FLAG_ABOVE
                            + " open reports. Review them and decide whether to suspend it.",
                    new NotificationTarget(TargetType.RESTAURANT, restaurant.getId()));
        }
    }
}
