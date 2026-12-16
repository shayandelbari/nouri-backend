package com.shayanalejandra.nouri.service.feedback;

import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.dto.report.ReportRequest;
import com.shayanalejandra.nouri.dto.report.ReportResolutionRequest;
import com.shayanalejandra.nouri.dto.report.ReportResponse;
import com.shayanalejandra.nouri.entity.feedback.Report;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.security.Ownership;
import com.shayanalejandra.nouri.repository.feedback.ReportRepository;
import com.shayanalejandra.nouri.repository.order.TransactionRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Reports (reports/{id}): a client tells the admins about a problem with a restaurant.
 * Lifecycle: OPEN -> RESOLVED or DISMISSED by an admin, who leaves a note.
 * Restaurants and transactions are only read here, so their repositories are used directly
 * (RestaurantService and TransactionService hold the rules for changing them).
 * Admin methods are only called from @AdminOnly endpoints: Spring Security has already checked the role.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportService {

    private final ReportRepository reportRepository;
    private final RestaurantRepository restaurantRepository;
    private final TransactionRepository transactionRepository;

    /**
     * Creates an OPEN report.
     * Fails if the restaurant doesn't exist (404), or the optional
     * transaction doesn't exist (404), isn't the client's (403) or is from another restaurant (409)
     */
    public ReportResponse createReport(String clientId, ReportRequest request) {
        if (!restaurantRepository.existsById(request.restaurantId())) {
            throw new NotFoundException("Restaurant not found");
        }

        //Only checked when the report is about a specific order
        if (request.transactionId() != null) {
            Transaction transaction = transactionRepository.findById(request.transactionId())
                    .orElseThrow(() -> new NotFoundException("Transaction not found"));

            Ownership.requireClient(transaction.getClientId(), clientId, "transaction");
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

        Report saved = reportRepository.save(report);
        //The description is free text from the client: saved on the report, not logged
        log.info("Report {} ({}) opened by client {} about restaurant {}", saved.getId(), saved.getCategory(),
                clientId, request.restaurantId());
        return ReportResponse.from(saved);
    }

    /** The caller's own reports, in every status. */
    public List<ReportResponse> getMyReports(String clientId) {
        return reportRepository.findAllByClientId(clientId).stream()
                .map(ReportResponse::from)
                .toList();
    }

    /** Admin: every report, in every status. */
    public List<ReportResponse> getAllReports() {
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
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new NotFoundException("Report not found"));

        if (report.getStatus() != Report.ReportStatus.OPEN
                && report.getStatus() != Report.ReportStatus.IN_REVIEW) {
            throw new ConflictException("This report is already closed");
        }

        report.setStatus(status);
        report.setResolvedByUid(adminUid);
        report.setResolutionNote(request.note());
        ReportResponse response = ReportResponse.from(reportRepository.save(report));
        log.info("Report {} closed as {} by admin {}", reportId, status, adminUid);
        return response;
    }
}
