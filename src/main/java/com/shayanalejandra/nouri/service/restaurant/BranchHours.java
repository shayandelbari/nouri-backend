package com.shayanalejandra.nouri.service.restaurant;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import com.shayanalejandra.nouri.entity.restaurant.Branch;
import com.shayanalejandra.nouri.entity.restaurant.SpecialHours;
import com.shayanalejandra.nouri.entity.restaurant.WorkingHours;

/**
 * Reads a branch's opening hours (workingHours / specialHours) to say when it closes today.
 * Used by checkout and payment: an order has to be picked up before the branch closes.
 * Same rules as the Android app's BranchHours, which shows "Closes at 9:00 PM" under each food.
 *
 * The hours are Strings in the restaurant's local time (see WorkingHours), so "today" is today in Montreal.
 */
public final class BranchHours {

    /** Every restaurant on Nouri is in Montreal */
    private static final ZoneId RESTAURANT_ZONE = ZoneId.of("America/Montreal");

    private BranchHours() {
    }

    /**
     * When the branch closes today, or null if it has no hours set (then there's no limit from the hours).
     * A branch that's closed today (paused, a closed special day, or no hours for today's weekday) gives
     * {@code now}: nothing can be picked up there anymore today.
     * In order: TEMPORARILY_CLOSED = closed; a special day for today wins over the usual hours; else the
     * usual hours of today's weekday that are valid today. With several shifts, the latest end counts,
     * and an end before the start is after midnight (tomorrow).
     */
    public static Instant closesToday(Branch branch, Instant now) {
        if (branch.getStatus() == Branch.BranchStatus.TEMPORARILY_CLOSED) {
            return now;
        }
        LocalDate date = LocalDate.ofInstant(now, RESTAURANT_ZONE);

        //1. A special day (holiday, event...) replaces the usual hours
        //Firestore leaves a missing list as null
        List<SpecialHours> specialHours = branch.getSpecialHours() == null ? List.of() : branch.getSpecialHours();
        List<WorkingHours> workingHours = branch.getWorkingHours() == null ? List.of() : branch.getWorkingHours();
        for (SpecialHours special : specialHours) {
            if (!date.toString().equals(special.getDate())) {
                continue;
            }
            if (special.isClosed()) {
                return now;
            }
            LocalTime start = parseTime(special.getStartTime());
            LocalTime end = parseTime(special.getEndTime());
            return end == null ? null : at(date, start, end);
        }

        //2. The usual hours. None at all = the restaurant never set them: no limit
        if (workingHours.isEmpty()) {
            return null;
        }
        Instant latestEnd = null;
        for (WorkingHours hours : workingHours) {
            if (!isToday(hours, date)) {
                continue;
            }
            LocalTime start = parseTime(hours.getStartTime());
            LocalTime end = parseTime(hours.getEndTime());
            if (start == null || end == null) {
                continue;
            }
            Instant closes = at(date, start, end);
            if (latestEnd == null || closes.isAfter(latestEnd)) {
                latestEnd = closes;
            }
        }
        //Hours are set, but none for today: closed today
        return latestEnd == null ? now : latestEnd;
    }

    /** Help function: the end time on this date, or on the next day when it's before the start (past midnight) */
    private static Instant at(LocalDate date, LocalTime start, LocalTime end) {
        LocalDate endDate = start != null && end.isBefore(start) ? date.plusDays(1) : date;
        return endDate.atTime(end).atZone(RESTAURANT_ZONE).toInstant();
    }

    /** Help function: these hours are for this date's weekday and valid on this date */
    private static boolean isToday(WorkingHours hours, LocalDate date) {
        if (hours.getDayOfWeek() != date.getDayOfWeek()) {
            return false;
        }
        LocalDate from = parseDate(hours.getValidStartDate());
        LocalDate until = parseDate(hours.getValidEndDate());
        return (from == null || !date.isBefore(from)) && (until == null || !date.isAfter(until));
    }

    /** Help function: "21:30" -> 21:30, or null if missing or unreadable */
    private static LocalTime parseTime(String text) {
        if (text == null) {
            return null;
        }
        try {
            return LocalTime.parse(text);
        } catch (DateTimeException e) {
            return null;
        }
    }

    /** Help function: "2026-12-18" -> the date, or null if missing or unreadable (= no limit) */
    private static LocalDate parseDate(String text) {
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeException e) {
            return null;
        }
    }
}
