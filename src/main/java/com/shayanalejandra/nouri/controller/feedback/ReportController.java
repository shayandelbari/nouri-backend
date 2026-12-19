package com.shayanalejandra.nouri.controller.feedback;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.shayanalejandra.nouri.dto.report.FlaggedRestaurantResponse;
import com.shayanalejandra.nouri.dto.report.ReportRequest;
import com.shayanalejandra.nouri.dto.report.ReportResponse;
import com.shayanalejandra.nouri.security.AdminOnly;
import com.shayanalejandra.nouri.security.ClientOnly;
import com.shayanalejandra.nouri.security.CurrentUid;
import com.shayanalejandra.nouri.service.feedback.ReportService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Reports. Clients send them, one per picked-up order; admins only see the restaurants that got too many.
 * The admin's action is PATCH /api/restaurants/{id}/suspend (RestaurantController).
 * See FoodItemController for what each Spring annotation does.
 */
@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    /**
     * Client: reports one of its picked-up orders. 204 No Content. 400 for NO_SHOW (restaurants only),
     * 403 if it isn't the client's order, 404 if it or its restaurant isn't found, 409 if not picked up or already reported.
     */
    @ClientOnly
    @PostMapping
    public ResponseEntity<Void> createReport(@CurrentUid String uid, @Valid @RequestBody ReportRequest request) {
        reportService.createReport(uid, request);
        return ResponseEntity.noContent().build();
    }

    /** Client: ids of its orders (transactions) it already reported (empty list if none). */
    @ClientOnly
    @GetMapping("/me")
    public List<String> getMyReportedTransactions(@CurrentUid String uid) {
        return reportService.getMyReportedTransactionIds(uid);
    }

    /** Admin: every report, open and resolved, newest first (empty list if none). */
    @AdminOnly
    @GetMapping
    public List<ReportResponse> getAllReports() {
        return reportService.getAllReports();
    }

    /** Admin: the restaurants that need a decision, with their reports (empty list if none). */
    @AdminOnly
    @GetMapping("/flagged")
    public List<FlaggedRestaurantResponse> getFlaggedRestaurants() {
        return reportService.getFlaggedRestaurants();
    }
}
