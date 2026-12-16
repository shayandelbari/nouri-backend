package com.shayanalejandra.nouri.dto.categoryRequest;

/**
 * Admin approves a request. Both fields are optional, so {} is a valid body:
 * finalName corrects the name (null = keep proposedName), adminNote is a message for the restaurant.
 */
public record CategoryApprovalRequest(
        String finalName,
        String adminNote
) {}
