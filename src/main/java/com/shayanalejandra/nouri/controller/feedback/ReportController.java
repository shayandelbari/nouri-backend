package com.shayanalejandra.nouri.controller.feedback;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.shayanalejandra.nouri.dto.report.ReportRequest;
import com.shayanalejandra.nouri.dto.report.ReportResolutionRequest;
import com.shayanalejandra.nouri.dto.report.ReportResponse;
import com.shayanalejandra.nouri.entity.feedback.Report;
import com.shayanalejandra.nouri.service.feedback.ReportService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Reports. Clients send them and see their own; admins see all of them and close them.
 * The caller's id is always their uid from the verified token.
 * See FoodItemController for what each Spring annotation does.
 */
@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    /** Client: its own reports. */
    @GetMapping("/me")
    public List<ReportResponse> getMyReports(@AuthenticationPrincipal Jwt token) {
        return reportService.getMyReports(token.getSubject());
    }

    /** Admin: every report. */
    @GetMapping
    public List<ReportResponse> getAllReports(@AuthenticationPrincipal Jwt token) {
        return reportService.getAllReports(token.getSubject());
    }

    /** Client: 201 Created, as OPEN. */
    @PostMapping
    public ResponseEntity<ReportResponse> createReport(@AuthenticationPrincipal Jwt token,
                                                       @Valid @RequestBody ReportRequest request) {
        ReportResponse created = reportService.createReport(token.getSubject(), request);
        return ResponseEntity.created(URI.create("/api/reports/" + created.id())).body(created);
    }

    /** Admin: OPEN or IN_REVIEW -> RESOLVED, with a note. 409 if already closed. */
    @PatchMapping("/{id}/resolve")
    public ReportResponse resolveReport(@AuthenticationPrincipal Jwt token, @PathVariable String id,
                                        @Valid @RequestBody ReportResolutionRequest request) {
        return reportService.closeReport(token.getSubject(), id, request, Report.ReportStatus.RESOLVED);
    }

    /** Admin: OPEN or IN_REVIEW -> DISMISSED, with a note. 409 if already closed. */
    @PatchMapping("/{id}/dismiss")
    public ReportResponse dismissReport(@AuthenticationPrincipal Jwt token, @PathVariable String id,
                                        @Valid @RequestBody ReportResolutionRequest request) {
        return reportService.closeReport(token.getSubject(), id, request, Report.ReportStatus.DISMISSED);
    }
}
