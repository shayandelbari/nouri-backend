package com.shayanalejandra.nouri.dto.branch;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Restaurant creates or edits one of its branches.
 * No restaurantId, restaurantName or status: they come from the caller's restaurant, and status has its own endpoints.
 * No name either: the server names the branch after its neighbourhood (BranchService).
 * Times and dates arrive as java.time types ("09:00", "2026-12-24"), so a bad format is a 400 here,
 * and the service stores them as Strings (Firestore can't store LocalTime/LocalDate).
 */
public record BranchRequest(
        //@Valid also checks the fields inside it
        @Valid
        @NotNull(message = "location is required")
        LocationRequest location,

        String phone,

        //Optional. @Valid also checks the fields of every element in the list
        @Valid
        List<WorkingHoursRequest> workingHours,

        @Valid
        List<SpecialHoursRequest> specialHours
) {

    /** Only the address: the server looks up the coordinates (GeocodingService). lat/lng in the request are ignored. */
    public record LocationRequest(
            @NotBlank(message = "address is required")
            String address
    ) {}

    /** One weekly opening slot. endTime before startTime = closes after midnight. */
    public record WorkingHoursRequest(
            @NotNull(message = "dayOfWeek is required")
            DayOfWeek dayOfWeek, //"MONDAY" ... "SUNDAY"

            @NotNull(message = "startTime is required")
            LocalTime startTime,

            @NotNull(message = "endTime is required")
            LocalTime endTime,

            //Optional: the dates this slot applies between (null = always)
            LocalDate validStartDate,
            LocalDate validEndDate
    ) {}

    /** A one-day exception (holiday, event): closed all day, or open with other hours. */
    public record SpecialHoursRequest(
            @NotNull(message = "date is required")
            LocalDate date,

            boolean closed,

            //Only used when closed = false
            LocalTime startTime,
            LocalTime endTime,

            String reason
    ) {}
}
