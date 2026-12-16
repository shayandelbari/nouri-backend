package com.shayanalejandra.nouri.controller.feedback;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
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
import com.shayanalejandra.nouri.security.AdminOnly;
import com.shayanalejandra.nouri.security.ClientOnly;
import com.shayanalejandra.nouri.security.CurrentUid;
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
    @ClientOnly
    @GetMapping("/me")
    public List<ReportResponse> getMyReports(@CurrentUid String uid) {
        return reportService.getMyReports(uid);
    }

    /** Admin: every report. */
    @AdminOnly
    @GetMapping
    public List<ReportResponse> getAllReports() {
        return reportService.getAllReports();
    }

    /** Client: 201 Created, as OPEN. */
    @ClientOnly
    @PostMapping
    public ResponseEntity<ReportResponse> createReport(@CurrentUid String uid,
                                                       @Valid @RequestBody ReportRequest request) {
        ReportResponse created = reportService.createReport(uid, request);
        return ResponseEntity.created(URI.create("/api/reports/" + created.id())).body(created);
    }

    /** Admin: OPEN or IN_REVIEW -> RESOLVED, with a note. 409 if already closed. */
    @AdminOnly
    @PatchMapping("/{id}/resolve")
    public ReportResponse resolveReport(@CurrentUid String uid, @PathVariable String id,
                                        @Valid @RequestBody ReportResolutionRequest request) {
        return reportService.closeReport(uid, id, request, Report.ReportStatus.RESOLVED);
    }

    /** Admin: OPEN or IN_REVIEW -> DISMISSED, with a note. 409 if already closed. */
    @AdminOnly
    @PatchMapping("/{id}/dismiss")
    public ReportResponse dismissReport(@CurrentUid String uid, @PathVariable String id,
                                        @Valid @RequestBody ReportResolutionRequest request) {
        return reportService.closeReport(uid, id, request, Report.ReportStatus.DISMISSED);
    }
}
