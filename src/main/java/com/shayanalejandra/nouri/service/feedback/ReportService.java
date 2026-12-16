package com.shayanalejandra.nouri.service.feedback;

import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.dto.report.ReportRequest;
import com.shayanalejandra.nouri.dto.report.ReportResolutionRequest;
import com.shayanalejandra.nouri.dto.report.ReportResponse;
import com.shayanalejandra.nouri.entity.feedback.Report;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.feedback.ReportRepository;
import com.shayanalejandra.nouri.repository.order.TransactionRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;
import com.shayanalejandra.nouri.service.identity.UserService;

import lombok.RequiredArgsConstructor;

/**
 * Reports (reports/{id}): a client tells the admins about a problem with a restaurant.
 * Lifecycle: OPEN -> RESOLVED or DISMISSED by an admin, who leaves a note.
 * Restaurants and transactions are only read here, so their repositories are used directly
 * (RestaurantService and TransactionService hold the rules for changing them).
 * Admin methods start with userService.requireRole(adminUid, ADMIN): 403 for any other role.
 */
@Service
@RequiredArgsConstructor
public class ReportService {

    private final ReportRepository reportRepository;
    private final RestaurantRepository restaurantRepository;
    private final TransactionRepository transactionRepository;
    private final UserService userService;

    /**
     * Creates an OPEN report.
     * Fails if the caller isn't a client (403), the restaurant doesn't exist (404), or the optional
     * transaction doesn't exist (404), isn't the client's (403) or is from another restaurant (409)
     */
    public ReportResponse createReport(String clientId, ReportRequest request) {
        userService.requireProfile(clientId, User.UserRole.CLIENT);

        if (!restaurantRepository.existsById(request.restaurantId())) {
            throw new NotFoundException("Restaurant not found");
        }

        //Only checked when the report is about a specific order
        if (request.transactionId() != null) {
            Transaction transaction = transactionRepository.findById(request.transactionId())
                    .orElseThrow(() -> new NotFoundException("Transaction not found"));

            if (!Objects.equals(transaction.getClientId(), clientId)) {
                throw new ForbiddenException("This transaction belongs to another client");
            }
            if (!Objects.equals(transaction.getRestaurantId(), request.restaurantId())) {
                throw new ConflictException("This transaction is from another restaurant");
            }
        }

        Report report = new Report();
        report.setClientId(clientId);
        report.setRestaurantId(request.restaurantId());
        report.setTransactionId(request.transactionId()); //null = not about a specific order
        report.setCategory(request.category());
        report.setDescription(request.description());
        //status stays OPEN (the entity's default)

        return ReportResponse.from(reportRepository.save(report));
    }

    /** The caller's own reports, in every status. */
    public List<ReportResponse> getMyReports(String clientId) {
        return reportRepository.findAllByClientId(clientId).stream()
                .map(ReportResponse::from)
                .toList();
    }

    /** Admin: every report, in every status. */
    public List<ReportResponse> getAllReports(String adminUid) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);

        return reportRepository.findAll().stream()
                .map(ReportResponse::from)
                .toList();
    }

    /**
     * Admin: closes a report as RESOLVED or DISMISSED, saving who closed it and the note.
     * 409 if it was already closed (only OPEN or IN_REVIEW reports can be closed)
     */
    public ReportResponse closeReport(String adminUid, String reportId, ReportResolutionRequest request,
                                      Report.ReportStatus status) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);

        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new NotFoundException("Report not found"));

        if (report.getStatus() != Report.ReportStatus.OPEN
                && report.getStatus() != Report.ReportStatus.IN_REVIEW) {
            throw new ConflictException("This report is already closed");
        }

        report.setStatus(status);
        report.setResolvedByUid(adminUid);
        report.setResolutionNote(request.note());
        return ReportResponse.from(reportRepository.save(report));
    }
}
