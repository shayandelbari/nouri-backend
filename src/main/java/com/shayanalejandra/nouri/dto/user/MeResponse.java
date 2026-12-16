package com.shayanalejandra.nouri.dto.user;

import java.time.Instant;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.entity.identity.User;

/**
 * What GET/POST /api/me return: the caller's account.
 * Only fields the apps need; internal ones (fcmTokens, updatedAt) stay on the server.
 */
public record MeResponse(
        String uid,
        String email,
        User.UserRole role,
        User.AccountStatus status,
        boolean profileComplete, //false = send the user to the profile form (onboarding)
        Instant createdAt) {

    public static MeResponse from(User user) {
        return new MeResponse(
                user.getId(),
                user.getEmail(),
                user.getRole(),
                user.getStatus(),
                user.isProfileComplete(),
                toInstant(user.getCreatedAt()));
    }

    /** Firestore's Timestamp -> java.time.Instant, which JSON writes as "2026-11-14T03:12:45.123Z". */
    private static Instant toInstant(Timestamp ts) {
        return ts == null ? null : Instant.ofEpochSecond(ts.getSeconds(), ts.getNanos());
    }
}
