package com.shayanalejandra.nouri.dto.report;

import jakarta.validation.constraints.NotBlank;

/** Admin closes a report (resolve or dismiss) and says why. */
public record ReportResolutionRequest(
        @NotBlank
        String note
) {}
