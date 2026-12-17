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
import com.shayanalejandra.nouri.entity.feedback.Report;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.entity.notification.Notification.NotificationType;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget.TargetType;
import com.shayanalejandra.nouri.entity.restaurant.Restaurant;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.feedback.ReportRepository;
import com.shayanalejandra.nouri.repository.identity.UserRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;
import com.shayanalejandra.nouri.service.notification.NotificationService;

import lombok.RequiredArgsConstructor;

/**
 * Reports: clients report a restaurant, and once it has more than FLAG_ABOVE open reports it's flagged to the admins.
 * Admins don't handle reports one by one: their only action is suspending the restaurant
 * (RestaurantService.suspendRestaurant), which resolves its reports, so the count starts again if it's approved later.
 * Deidentified: nothing here says who sent a report. Nothing is logged here either: RequestLoggingFilter writes
 * the caller's uid for each request, so a line about the restaurant next to it would show who reported it.
 */
@Service
@RequiredArgsConstructor
public class ReportService {

    /** A restaurant is flagged when it has more open reports than this, each from a different client. */
    static final int FLAG_ABOVE = 3;

    private final ReportRepository reportRepository;
    private final RestaurantRepository restaurantRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    /**
     * Client: reports a restaurant.
     * Fails if it isn't an APPROVED restaurant (404) or this client already has an open report about it (409)
     */
    public void createReport(String clientId, ReportRequest request) {
        Restaurant restaurant = restaurantRepository.findById(request.restaurantId())
                .filter(found -> found.getStatus() == Restaurant.RestaurantStatus.APPROVED)
                .orElseThrow(() -> new NotFoundException("Restaurant not found"));

        String reportId = ReportRepository.idFor(clientId, restaurant.getId());
        boolean alreadyReported = reportRepository.findById(reportId)
                .filter(existing -> existing.getStatus() == Report.ReportStatus.OPEN)
                .isPresent();
        if (alreadyReported) {
            throw new ConflictException("You have already reported this restaurant");
        }

        Report report = new Report();
        report.setId(reportId); //replaces this client's RESOLVED report, if there is one
        report.setRestaurantId(restaurant.getId());
        report.setCategory(request.category());
        report.setDescription(request.description());
        //status stays OPEN (the entity's default)
        reportRepository.save(report);

        notifyAdminsIfFlagged(restaurant);
    }

    /** Admin: the APPROVED restaurants with more than FLAG_ABOVE open reports, most reported first. */
    public List<FlaggedRestaurantResponse> getFlaggedRestaurants() {
        Map<String, List<Report>> flagged = reportRepository.findAllOpen().stream()
                .collect(Collectors.groupingBy(Report::getRestaurantId));
        flagged.values().removeIf(reports -> reports.size() <= FLAG_ABOVE);

        return restaurantRepository.findAllByIds(flagged.keySet()).values().stream()
                .filter(restaurant -> restaurant.getStatus() == Restaurant.RestaurantStatus.APPROVED)
                .map(restaurant -> FlaggedRestaurantResponse.from(restaurant, flagged.get(restaurant.getId())))
                .sorted(Comparator.comparingInt(FlaggedRestaurantResponse::reportCount).reversed())
                .toList();
    }

    /** Used by RestaurantService when an admin suspends the restaurant. */
    public void resolveReports(String restaurantId) {
        reportRepository.resolveAllByRestaurantId(restaurantId);
    }

    /**
     * Help function: tells every admin, once per time the restaurant gets flagged. The event key is the date of its
     * oldest open report: the same for the 4th, 5th, 6th... report, but a new one after a suspension
     */
    private void notifyAdminsIfFlagged(Restaurant restaurant) {
        List<Report> open = reportRepository.findAllOpenByRestaurantId(restaurant.getId());
        if (open.size() <= FLAG_ABOVE) {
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
