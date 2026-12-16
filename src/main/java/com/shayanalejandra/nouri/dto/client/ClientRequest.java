package com.shayanalejandra.nouri.dto.client;

import java.time.LocalDate;
import java.util.List;

import com.shayanalejandra.nouri.entity.shared.Allergen;
import com.shayanalejandra.nouri.entity.shared.Location;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;

/**
 * Body of the client's create/update profile calls.
 * No id or stripeCustomerId: the id is the caller's uid (from the token) and Stripe ids are set by the server.
 */
public record ClientRequest(
        @NotBlank(message = "name is required")
        String name,

        //Optional. JSON "2000-05-14"; stored as the String "yyyy-MM-dd" (Firestore can't store LocalDate)
        @Past(message = "dob must be in the past")
        LocalDate dob,

        String phone,
        Location location,

        //Optional, null = false (no notifications from favorite branches)
        Boolean notifyFavorites,

        //Optional: allergens the client wants hidden when browsing postings
        List<Allergen> allergenFilter
) {}
