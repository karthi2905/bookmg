package com.bookmg.core.model;

/**
 * Metric summary record aggregating space reservation statistics for an organizational department.
 * Used for generating sorted enterprise reports via TreeMap (Day 8 requirement).
 */
public class DepartmentBookingStats {
    private final String department;
    private int totalBookings;
    private int confirmedBookings;
    private int pendingBookings;
    private int cancelledBookings;
    private double totalHoursBooked;

    public DepartmentBookingStats(String department) {
        this.department = department != null ? department.trim().toUpperCase() : "UNKNOWN";
    }

    public void recordBooking(Booking booking, double hours) {
        this.totalBookings++;
        this.totalHoursBooked += hours;
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            this.confirmedBookings++;
        } else if (booking.getStatus() == BookingStatus.PENDING_APPROVAL) {
            this.pendingBookings++;
        } else if (booking.getStatus() == BookingStatus.CANCELLED) {
            this.cancelledBookings++;
        }
    }

    public String getDepartment() {
        return department;
    }

    public int getTotalBookings() {
        return totalBookings;
    }

    public int getConfirmedBookings() {
        return confirmedBookings;
    }

    public int getPendingBookings() {
        return pendingBookings;
    }

    public int getCancelledBookings() {
        return cancelledBookings;
    }

    public double getTotalHoursBooked() {
        return totalHoursBooked;
    }

    @Override
    public String toString() {
        return String.format("Dept: %-14s | Total: %2d | Confirmed: %2d | Pending: %2d | Cancelled: %2d | Hours: %5.1fh",
                department, totalBookings, confirmedBookings, pendingBookings, cancelledBookings, totalHoursBooked);
    }
}
