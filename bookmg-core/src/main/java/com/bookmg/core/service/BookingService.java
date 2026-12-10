package com.bookmg.core.service;

import com.bookmg.core.exception.BookingConflictException;
import com.bookmg.core.exception.InvalidBookingException;
import com.bookmg.core.exception.ResourceNotFoundException;
import com.bookmg.core.exception.UnauthorizedBookingException;
import com.bookmg.core.model.*;
import com.bookmg.core.repository.CrudRepository;
import com.bookmg.core.repository.jdbc.JdbcBookingRepository;
import com.bookmg.core.strategy.ApprovalPolicyEngine;
import com.bookmg.core.strategy.ApprovalStrategy;
import com.bookmg.core.strategy.RecurrenceStrategy;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Core business service responsible for reservation management, conflict checking,
 * recurring meetings engine (FR5), waitlist queue (Day 7), and sorted utilization analytics (Day 8).
 *
 * Enforces:
 *   - Business Rule 1: Double-Booking / Interval Conflict Prevention (checked {@link BookingConflictException})
 *   - Business Rule 2: Operating Hours, Duration & Role Policy Constraints (unchecked {@link InvalidBookingException})
 */
public class BookingService {
    public static final LocalTime OPERATING_HOURS_START = LocalTime.of(8, 0);
    public static final LocalTime OPERATING_HOURS_END = LocalTime.of(20, 0);
    public static final int MAX_ADVANCE_DAYS = 90;
    public static final int MIN_DURATION_MINUTES = 15;

    private final CrudRepository<Booking, String> bookingRepository;
    private final ResourceService resourceService;
    private final UserService userService;

    // Day 7: Queue for waitlisted booking requests when rooms are fully booked
    private final Queue<Booking> waitlistQueue = new ArrayDeque<>();

    public BookingService(CrudRepository<Booking, String> bookingRepository,
                          ResourceService resourceService,
                          UserService userService) {
        this.bookingRepository = bookingRepository;
        this.resourceService = resourceService;
        this.userService = userService;
    }

    // =========================================================================
    // Overloaded Reservation Creation Methods (Compile-time Polymorphism)
    // =========================================================================

    /**
     * Primary booking creation method taking entity instances (FR4).
     *
     * @throws BookingConflictException checked exception when interval conflict is detected (Rule 1)
     * @throws InvalidBookingException  unchecked exception when booking rules are violated (Rule 2)
     */
    public Booking createBooking(User user, Resource resource, LocalDate date,
                                 LocalTime startTime, LocalTime endTime, String purpose)
            throws BookingConflictException {

        if (user == null) {
            throw new IllegalArgumentException("User cannot be null");
        }
        if (resource == null) {
            throw new IllegalArgumentException("Resource cannot be null");
        }

        // =====================================================================
        // ENFORCE BUSINESS RULE 2: Operational Bounds, Duration & Role Caps
        // =====================================================================
        enforceBusinessRule2(user, resource, date, startTime, endTime, purpose);

        // =====================================================================
        // ENFORCE BUSINESS RULE 1: Double-Booking / Interval Overlap Conflict
        // =====================================================================
        enforceBusinessRule1(resource, date, startTime, endTime);

        // =====================================================================
        // Evaluate Lifecycle Status via Strategy Pattern
        // =====================================================================
        ApprovalStrategy strategy = ApprovalPolicyEngine.resolveStrategy(resource);
        Booking booking = new Booking(Booking.generateNextId(), user, resource, date,
                startTime, endTime, BookingStatus.CONFIRMED, purpose, LocalDateTime.now());

        BookingStatus initialStatus = strategy.evaluateApproval(booking, user, resource);
        booking.setStatus(initialStatus);

        return bookingRepository.save(booking);
    }

    /**
     * Overloaded booking creation method resolving entities by ID.
     */
    public Booking createBooking(String userId, String resourceId, LocalDate date,
                                 LocalTime startTime, LocalTime endTime, String purpose)
            throws BookingConflictException {

        User user = userService.getUserById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found with ID: " + userId));

        Resource resource = resourceService.getResourceById(resourceId);

        return createBooking(user, resource, date, startTime, endTime, purpose);
    }

    // =========================================================================
    // FR5: Recurring Bookings Engine & Series Management
    // =========================================================================

    /**
     * Schedules a recurring meeting series using RecurrenceStrategy (FR5).
     * Performs atomic batch validation: if any date encounters a conflict, the entire batch
     * is rolled back and a BookingConflictException is raised.
     */
    public List<Booking> createRecurringBooking(User user, Resource resource, LocalDate startDate,
                                                LocalDate untilDate, LocalTime startTime, LocalTime endTime,
                                                String purpose, RecurrenceStrategy recurrenceStrategy)
            throws BookingConflictException {

        if (recurrenceStrategy == null) {
            throw new IllegalArgumentException("RecurrenceStrategy cannot be null");
        }
        if (untilDate.isAfter(LocalDate.now().plusDays(MAX_ADVANCE_DAYS))) {
            throw new InvalidBookingException("ADVANCE_LIMIT_EXCEEDED",
                    "Recurring meeting series cannot exceed " + MAX_ADVANCE_DAYS + " days into the future.");
        }

        List<LocalDate> dates = recurrenceStrategy.generateDates(startDate, untilDate);
        if (dates.isEmpty()) {
            throw new InvalidBookingException("NO_OCCURRENCES_GENERATED", "Recurrence schedule produced no valid dates.");
        }

        // Validate basic rules for the time slot
        enforceBusinessRule2(user, resource, startDate, startTime, endTime, purpose);

        // 1. Dry-run conflict check across ALL occurrences to maintain atomic consistency
        for (LocalDate d : dates) {
            enforceBusinessRule1(resource, d, startTime, endTime);
        }

        // 2. Persist the series with unified recurrenceGroupId
        String recurrenceGroupId = "SERIES-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        ApprovalStrategy approvalStrategy = ApprovalPolicyEngine.resolveStrategy(resource);
        List<Booking> series = new ArrayList<>();

        for (LocalDate d : dates) {
            Booking b = new Booking(Booking.generateNextId(), user, resource, d,
                    startTime, endTime, BookingStatus.CONFIRMED,
                    purpose + " [" + recurrenceStrategy.getRecurrenceName() + " Series]",
                    LocalDateTime.now());
            b.setRecurrenceGroupId(recurrenceGroupId);
            b.setStatus(approvalStrategy.evaluateApproval(b, user, resource));
            series.add(b);
        }

        if (bookingRepository instanceof JdbcBookingRepository jdbcRepo) {
            jdbcRepo.saveSeriesAtomically(series);
        } else {
            series.forEach(bookingRepository::save);
        }

        return series;
    }

    /**
     * Cancels an entire recurring series in bulk by recurrenceGroupId (FR5).
     */
    public int cancelBookingSeries(String recurrenceGroupId, User requester) {
        if (recurrenceGroupId == null || recurrenceGroupId.trim().isEmpty()) {
            throw new IllegalArgumentException("Recurrence group ID cannot be blank");
        }

        List<Booking> series = bookingRepository.findAll().stream()
                .filter(b -> recurrenceGroupId.equalsIgnoreCase(b.getRecurrenceGroupId()) && b.getStatus().isActive())
                .toList();

        if (series.isEmpty()) {
            return 0;
        }

        // Authorization check: must own or have manager/admin role
        Booking first = series.get(0);
        if (!first.getUser().getId().equals(requester.getId()) && !requester.canApproveBookings()) {
            throw new UnauthorizedBookingException(requester.getId(), "ROLE_MANAGER or Owner",
                    "Cannot cancel recurring series owned by another user.");
        }

        for (Booking b : series) {
            b.setStatus(BookingStatus.CANCELLED);
            b.setActive(false);
            bookingRepository.save(b);
            promoteNextWaitlisted(b.getResource().getId(), b.getDate());
        }

        return series.size();
    }

    // =========================================================================
    // Day 7: Waitlist Queue Implementation
    // =========================================================================

    /**
     * Places a booking request on the FIFO waitlist when an overlap conflict occurs (Day 7).
     */
    public void addToWaitlist(Booking booking) {
        if (booking == null) {
            throw new IllegalArgumentException("Waitlisted booking cannot be null");
        }
        booking.setStatus(BookingStatus.PENDING_APPROVAL);
        waitlistQueue.offer(booking);
    }

    public Queue<Booking> getWaitlistQueue() {
        return new ArrayDeque<>(waitlistQueue);
    }

    public int getWaitlistSize() {
        return waitlistQueue.size();
    }

    /**
     * Attempts to promote the next eligible booking from the waitlist when a slot frees up.
     */
    public Optional<Booking> promoteNextWaitlisted(String resourceId, LocalDate date) {
        Iterator<Booking> iterator = waitlistQueue.iterator();
        while (iterator.hasNext()) {
            Booking candidate = iterator.next();
            if (candidate.getResource().getId().equalsIgnoreCase(resourceId) && candidate.getDate().equals(date)) {
                // Check if candidate no longer conflicts
                boolean hasConflict = bookingRepository.findAll().stream()
                        .filter(b -> b.getStatus().isActive() && b.getResource().getId().equalsIgnoreCase(resourceId))
                        .anyMatch(b -> b.overlaps(candidate.getDate(), candidate.getStartTime(), candidate.getEndTime()));

                if (!hasConflict) {
                    iterator.remove();
                    candidate.setStatus(BookingStatus.CONFIRMED);
                    candidate.setActive(true);
                    bookingRepository.save(candidate);
                    return Optional.of(candidate);
                }
            }
        }
        return Optional.empty();
    }

    // =========================================================================
    // Day 8: Map-Based Lookups, Groupings & Sorted Reports
    // =========================================================================

    /**
     * Map lookup: Index bookings by Resource ID for fast slot inspection (Day 8).
     */
    public Map<String, List<Booking>> getBookingsGroupedByResource() {
        Map<String, List<Booking>> map = new HashMap<>();
        for (Booking b : bookingRepository.findAll()) {
            map.computeIfAbsent(b.getResource().getId(), k -> new ArrayList<>()).add(b);
        }
        return Collections.unmodifiableMap(map);
    }

    /**
     * Map lookup: Index bookings by User ID (Day 8).
     */
    public Map<String, List<Booking>> getBookingsGroupedByUser() {
        Map<String, List<Booking>> map = new HashMap<>();
        for (Booking b : bookingRepository.findAll()) {
            map.computeIfAbsent(b.getUser().getId(), k -> new ArrayList<>()).add(b);
        }
        return Collections.unmodifiableMap(map);
    }

    /**
     * Generates a sorted department utilization report using TreeMap and Map.merge() (Day 8).
     */
    public Map<String, DepartmentBookingStats> getDepartmentBookingSummary() {
        // TreeMap guarantees natural alphabetical sorting of department keys
        Map<String, DepartmentBookingStats> summaryReport = new TreeMap<>();

        for (Booking b : bookingRepository.findAll()) {
            String dept = b.getUser() != null ? b.getUser().getDepartment() : "GENERAL";
            if (dept == null || dept.trim().isEmpty()) dept = "GENERAL";
            dept = dept.trim().toUpperCase();

            double hours = Duration.between(b.getStartTime(), b.getEndTime()).toMinutes() / 60.0;
            DepartmentBookingStats stats = summaryReport.computeIfAbsent(dept, DepartmentBookingStats::new);
            stats.recordBooking(b, hours);
        }

        return summaryReport;
    }

    // =========================================================================
    // Business Rule Enforcement Logic
    // =========================================================================

    public void enforceBusinessRule1(Resource resource, LocalDate date, LocalTime startTime, LocalTime endTime)
            throws BookingConflictException {

        List<Booking> existingBookings = (bookingRepository instanceof JdbcBookingRepository jdbcRepo)
                ? jdbcRepo.findConflictingBookings(resource.getId(), date, startTime, endTime)
                : bookingRepository.findAll().stream()
                    .filter(b -> b.getStatus().isActive())
                    .filter(b -> b.getResource().getId().equalsIgnoreCase(resource.getId()))
                    .filter(b -> b.getDate().equals(date))
                    .toList();

        for (Booking existing : existingBookings) {
            if (existing.overlaps(date, startTime, endTime)) {
                throw new BookingConflictException(
                        resource.getId(),
                        date,
                        startTime,
                        endTime,
                        existing.getId()
                );
            }
        }
    }

    public void enforceBusinessRule2(User user, Resource resource, LocalDate date,
                                     LocalTime startTime, LocalTime endTime, String purpose) {

        if (purpose == null || purpose.trim().isEmpty()) {
            throw new InvalidBookingException("BLANK_PURPOSE", "Meeting purpose / agenda cannot be blank.");
        }

        if (date.isBefore(LocalDate.now())) {
            throw new InvalidBookingException("PAST_DATE",
                    "Reservations cannot be made for past dates (attempted: " + date + ").");
        }

        if (date.isAfter(LocalDate.now().plusDays(MAX_ADVANCE_DAYS))) {
            throw new InvalidBookingException("ADVANCE_LIMIT_EXCEEDED",
                    "Reservations cannot be booked more than " + MAX_ADVANCE_DAYS + " days in advance.");
        }

        if (!startTime.isBefore(endTime)) {
            throw new InvalidBookingException("INVALID_TIME_SEQUENCE",
                    String.format("Start time (%s) must strictly precede end time (%s).", startTime, endTime));
        }

        if (startTime.isBefore(OPERATING_HOURS_START) || endTime.isAfter(OPERATING_HOURS_END)) {
            throw new InvalidBookingException("OUT_OF_OPERATING_HOURS",
                    String.format("Reservation window %s - %s falls outside enterprise operating hours (08:00 - 20:00).",
                            startTime, endTime));
        }

        long durationMinutes = Duration.between(startTime, endTime).toMinutes();
        if (durationMinutes < MIN_DURATION_MINUTES) {
            throw new InvalidBookingException("MIN_DURATION_VIOLATION",
                    String.format("Requested duration of %d minutes is below the minimum allowed (%d minutes).",
                            durationMinutes, MIN_DURATION_MINUTES));
        }

        long maxAllowedMinutes = user.getMaxBookingHours() * 60L;
        if (durationMinutes > maxAllowedMinutes) {
            throw new InvalidBookingException("ROLE_DURATION_LIMIT_EXCEEDED",
                    String.format("Requested duration of %d minutes exceeds maximum permitted limit for %s (%d hours / %d minutes).",
                            durationMinutes, user.getRole(), user.getMaxBookingHours(), maxAllowedMinutes));
        }
    }

    // =========================================================================
    // Query & Management Operations
    // =========================================================================

    public List<Booking> getAllBookings() {
        List<Booking> all = bookingRepository.findAll();
        Collections.sort(all);
        return all;
    }

    public List<Booking> getBookingsForResource(String resourceId, LocalDate date) {
        if (bookingRepository instanceof JdbcBookingRepository jdbcRepo) {
            return jdbcRepo.findByResourceAndDate(resourceId, date);
        }
        return bookingRepository.findAll().stream()
                .filter(b -> b.getResource().getId().equalsIgnoreCase(resourceId) && b.getDate().equals(date))
                .sorted()
                .collect(Collectors.toList());
    }

    public List<Booking> getBookingsForUser(String userId) {
        if (bookingRepository instanceof JdbcBookingRepository jdbcRepo) {
            return jdbcRepo.findByUserId(userId);
        }
        return bookingRepository.findAll().stream()
                .filter(b -> b.getUser().getId().equalsIgnoreCase(userId))
                .sorted()
                .collect(Collectors.toList());
    }

    public boolean cancelBooking(String bookingId, User requester) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new IllegalArgumentException("Booking not found with ID: " + bookingId));

        if (!booking.getUser().getId().equals(requester.getId()) && !requester.canApproveBookings()) {
            throw new UnauthorizedBookingException(requester.getId(), "ROLE_MANAGER or Owner",
                    "Cannot cancel booking owned by another user.");
        }

        booking.setStatus(BookingStatus.CANCELLED);
        booking.setActive(false);
        bookingRepository.save(booking);

        // Attempt to promote waitlisted booking
        promoteNextWaitlisted(booking.getResource().getId(), booking.getDate());
        return true;
    }
}
