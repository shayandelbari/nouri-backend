package com.shayanalejandra.nouri.dto.notification;

/** The number on the bell's badge. An object rather than a bare number, so fields can be added later. */
public record UnreadCountResponse(long count) {
}
