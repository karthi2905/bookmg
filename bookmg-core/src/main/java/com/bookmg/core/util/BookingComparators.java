package com.bookmg.core.util;

import com.bookmg.core.model.Booking;

import java.time.Duration;
import java.util.Comparator;

/**
 * Standard comparators for Booking entities (Day 8 requirement).
 */
public final class BookingComparators {

    private BookingComparators() {}

    /**
     * Comparator 2: Sorts reservations by duration descending (longest sessions first),
     * with secondary chronological tie-breaking on date and start time.
     */
    public static final Comparator<Booking> BY_DURATION_DESC_THEN_DATE =
            Comparator.comparing((Booking b) -> Duration.between(b.getStartTime(), b.getEndTime()).toMinutes(),
                            Comparator.reverseOrder())
                    .thenComparing(Booking::getDate)
                    .thenComparing(Booking::getStartTime)
                    .thenComparing(Booking::getId);

    /**
     * Chronological comparator ordering bookings strictly by date, start time, and ID.
     */
    public static final Comparator<Booking> CHRONOLOGICAL =
            Comparator.comparing(Booking::getDate)
                    .thenComparing(Booking::getStartTime)
                    .thenComparing(Booking::getId);
}
