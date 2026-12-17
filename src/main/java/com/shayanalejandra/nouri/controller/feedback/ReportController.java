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
import com.shayanalejandra.nouri.security.AdminOnly;
import com.shayanalejandra.nouri.security.ClientOnly;
import com.shayanalejandra.nouri.security.CurrentUid;
import com.shayanalejandra.nouri.service.feedback.ReportService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Reports. Clients send them; admins only see the restaurants that got too many.
 * The admin's action is PATCH /api/restaurants/{id}/suspend (RestaurantController).
 * See FoodItemController for what each Spring annotation does.
 */
@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    /** Client: 204 No Content. 404 if the restaurant isn't approved, 409 if they already reported it. */
    @ClientOnly
    @PostMapping
    public ResponseEntity<Void> createReport(@CurrentUid String uid, @Valid @RequestBody ReportRequest request) {
        reportService.createReport(uid, request);
        return ResponseEntity.noContent().build();
    }

    /** Admin: the restaurants that need a decision, with their reports (empty list if none). */
    @AdminOnly
    @GetMapping("/flagged")
    public List<FlaggedRestaurantResponse> getFlaggedRestaurants() {
        return reportService.getFlaggedRestaurants();
    }
}
