package com.shayanalejandra.nouri.dto.client;

import java.time.LocalDate;
import java.util.List;

import com.shayanalejandra.nouri.entity.client.Client;
import com.shayanalejandra.nouri.entity.shared.Allergen;
import com.shayanalejandra.nouri.entity.shared.Location;

/** The client's profile. stripeCustomerId stays on the server. */
public record ClientResponse(
        String id,
        String name,
        LocalDate dob,
        String phone,
        Location location,
        boolean notifyFavorites,
        List<Allergen> allergenFilter
) {

    /** Same helper functions to turn an entity into a DTO like in catalogue DTOs. */
    public static ClientResponse from(Client client) {
        return new ClientResponse(
                client.getId(),
                client.getName(),
                //LocalDate.parse reads the stored "yyyy-MM-dd" String back into a date
                client.getDob() != null ? LocalDate.parse(client.getDob()) : null,
                client.getPhone(),
                client.getLocation(),
                client.isNotifyFavorites(),
                client.getAllergenFilter());
    }
}
