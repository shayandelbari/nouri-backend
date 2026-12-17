package com.shayanalejandra.nouri.security;

import java.util.Objects;

import com.shayanalejandra.nouri.exception.ForbiddenException;

/**
 * Checks that a document belongs to the caller, e.g. a restaurant editing its own branch.
 * The role is already checked on the controller (@RestaurantOnly, @ClientOnly); this is the per-document part,
 * which needs the loaded document, so services call it right after findById:
 *   Ownership.requireRestaurant(branch.getRestaurantId(), restaurantId, "branch");
 */
public final class Ownership {

    private Ownership() {
    }

    /** 403 "This {what} belongs to another restaurant" unless ownerId is the caller's uid. */
    public static void requireRestaurant(String ownerId, String uid, String what) {
        if (!Objects.equals(ownerId, uid)) {
            throw new ForbiddenException("This " + what + " belongs to another restaurant");
        }
    }

    /** 403 "This {what} belongs to another client" unless ownerId is the caller's uid. */
    public static void requireClient(String ownerId, String uid, String what) {
        if (!Objects.equals(ownerId, uid)) {
            throw new ForbiddenException("This " + what + " belongs to another client");
        }
    }

    /** 403 "This {what} belongs to someone else" unless ownerId is the caller's uid. For things any role can own. */
    public static void requireUser(String ownerId, String uid, String what) {
        if (!Objects.equals(ownerId, uid)) {
            throw new ForbiddenException("This " + what + " belongs to someone else");
        }
    }
}
