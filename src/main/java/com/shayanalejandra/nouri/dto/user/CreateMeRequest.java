package com.shayanalejandra.nouri.dto.user;

import jakarta.validation.constraints.NotNull;

/**
 * Body of POST /api/me, sent once right after Firebase sign-up:
 *   { "role": "CLIENT" }  or  { "role": "RESTAURANT" }
 *
 * No uid or email here: both come from the verified ID token, so a caller can't claim someone else's.
 */
public record CreateMeRequest(
        @NotNull(message = "role is required")
        SignupRole role) {

    /**
     * The roles a person may pick for themselves. ADMIN is deliberately missing:
     * a body with "ADMIN" can't be turned into this enum, so the request is rejected with 400.
     */
    public enum SignupRole {
        CLIENT,
        RESTAURANT
    }
}
