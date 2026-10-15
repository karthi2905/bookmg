package com.bookmg.core;

import com.bookmg.core.exception.BookingConflictException;
import com.bookmg.core.model.*;
import com.bookmg.core.repository.InMemoryRepository;
import com.bookmg.core.service.ApprovalService;
import com.bookmg.core.service.BookingService;
import com.bookmg.core.service.ResourceService;
import com.bookmg.core.service.UserService;
import com.bookmg.core.strategy.DailyRecurrenceStrategy;
import com.bookmg.core.strategy.WeeklyRecurrenceStrategy;
import com.bookmg.core.util.BookingComparators;
import com.bookmg.core.util.DataInitializer;
import com.bookmg.core.util.ResourceComparators;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Day 8 — Map Lookups, Sorted Report (TreeMap + Map.merge), 2 Comparators & FR4–FR6")
class Day8MapsAndComparatorsTest {

    private InMemoryRepository<User> userRepo;
    private InMemoryRepository<Resource> resourceRepo;
    private InMemoryRepository<Booking> bookingRepo;

    private UserService userService;
    private ResourceService resourceService;
    private BookingService bookingService;
    private ApprovalService approvalService;

    private Employee employeeAlice;
    private Manager managerBob;
    private Admin adminCharlie;
    private MeetingRoom turingRoom;
    private MeetingRoom lovelaceRoom;

    @BeforeEach
    void setup() {
        userRepo = new InMemoryRepository<>();
        resourceRepo = new InMemoryRepository<>();
        bookingRepo = new InMemoryRepository<>();

        DataInitializer.initialize(userRepo, resourceRepo);

        userService = new UserService(userRepo);
        resourceService = new ResourceService(resourceRepo);
        bookingService = new BookingService(bookingRepo, resourceService, userService);
        approvalService = new ApprovalService(bookingRepo);

        employeeAlice = (Employee) userRepo.findById("USR-1004").orElseThrow();
        managerBob = (Manager) userRepo.findById("USR-1002").orElseThrow();
        adminCharlie = (Admin) userRepo.findById("USR-1001").orElseThrow();

        turingRoom = (MeetingRoom) resourceRepo.findById("RES-1001").orElseThrow();
        lovelaceRoom = (MeetingRoom) resourceRepo.findById("RES-1002").orElseThrow();
    }

    // =========================================================================
    // Map Lookups & Indexing (Day 8)
    // =========================================================================

    @Test
    @DisplayName("Day 8: Bookings can be indexed and grouped by Resource ID via Map")
    void testBookingsGroupedByResourceMap() throws BookingConflictException {
        LocalDate date = LocalDate.now().plusDays(3);
        bookingService.createBooking(employeeAlice, turingRoom, date, LocalTime.of(9, 0), LocalTime.of(10, 0), "Sync 1");
        bookingService.createBooking(managerBob, turingRoom, date, LocalTime.of(11, 0), LocalTime.of(12, 0), "Sync 2");
        bookingService.createBooking(adminCharlie, lovelaceRoom, date, LocalTime.of(14, 0), LocalTime.of(15, 0), "Board Sync");

        Map<String, List<Booking>> map = bookingService.getBookingsGroupedByResource();

        assertTrue(map.containsKey(turingRoom.getId()));
        assertEquals(2, map.get(turingRoom.getId()).size());
        assertEquals(1, map.get(lovelaceRoom.getId()).size());
    }

    // =========================================================================
    // Sorted Report via TreeMap & Map.merge() (Day 8)
    // =========================================================================

    @Test
    @DisplayName("Day 8: Department utilization report uses TreeMap to guarantee alphabetical sorting")
    void testDepartmentUtilizationReportTreeMap() throws BookingConflictException {
        LocalDate date = LocalDate.now().plusDays(4);
        bookingService.createBooking(employeeAlice, turingRoom, date, LocalTime.of(9, 0), LocalTime.of(10, 30), "Dev Sprint"); // 1.5h ENGINEERING
        bookingService.createBooking(adminCharlie, lovelaceRoom, date, LocalTime.of(13, 0), LocalTime.of(15, 0), "IT Architecture"); // 2.0h IT

        Map<String, DepartmentBookingStats> report = bookingService.getDepartmentBookingSummary();

        assertNotNull(report);
        List<String> keys = new ArrayList<>(report.keySet());

        // Alphabetical verification
        for (int i = 0; i < keys.size() - 1; i++) {
            assertTrue(keys.get(i).compareTo(keys.get(i + 1)) < 0, "Keys in TreeMap must be alphabetically sorted");
        }

        assertTrue(report.containsKey("ENGINEERING"));
        assertTrue(report.containsKey("IT"));
        assertEquals(1.5, report.get("ENGINEERING").getTotalHoursBooked(), 0.01);
        assertEquals(2.0, report.get("IT").getTotalHoursBooked(), 0.01);
    }

    // =========================================================================
    // 2 Comparators (Day 8)
    // =========================================================================

    @Test
    @DisplayName("Comparator 1: Resource capacity descending then name ascending")
    void testResourceComparator() {
        List<Resource> resources = new ArrayList<>(resourceService.getAllResources());
        resources.sort(ResourceComparators.BY_CAPACITY_DESC_THEN_NAME);

        for (int i = 0; i < resources.size() - 1; i++) {
            Resource r1 = resources.get(i);
            Resource r2 = resources.get(i + 1);
            assertTrue(r1.getCapacity() >= r2.getCapacity());
            if (r1.getCapacity() == r2.getCapacity()) {
                assertTrue(r1.getName().compareTo(r2.getName()) <= 0);
            }
        }
    }

    @Test
    @DisplayName("Comparator 2: Booking duration descending then date ascending")
    void testBookingComparator() throws BookingConflictException {
        LocalDate date = LocalDate.now().plusDays(2);
        Booking shortBooking = bookingService.createBooking(employeeAlice, turingRoom, date,
                LocalTime.of(9, 0), LocalTime.of(9, 30), "Quick 30m"); // 30 min
        Booking longBooking = bookingService.createBooking(managerBob, lovelaceRoom, date,
                LocalTime.of(10, 0), LocalTime.of(12, 0), "Deep 120m"); // 120 min

        List<Booking> list = new ArrayList<>(List.of(shortBooking, longBooking));
        list.sort(BookingComparators.BY_DURATION_DESC_THEN_DATE);

        assertEquals(longBooking.getId(), list.get(0).getId(), "Longer duration must sort first");
        assertEquals(shortBooking.getId(), list.get(1).getId());
    }

    // =========================================================================
    // FR5: Recurring Bookings Engine & Series Management
    // =========================================================================

    @Test
    @DisplayName("FR5: Schedules recurring daily meetings across date range")
    void testCreateRecurringDailyBookings() throws BookingConflictException {
        LocalDate start = LocalDate.now().plusDays(1);
        LocalDate until = LocalDate.now().plusDays(5);

        List<Booking> series = bookingService.createRecurringBooking(
                employeeAlice, turingRoom, start, until,
                LocalTime.of(15, 0), LocalTime.of(16, 0),
                "Daily Standup", new DailyRecurrenceStrategy()
        );

        assertEquals(5, series.size());
        String groupId = series.get(0).getRecurrenceGroupId();
        assertNotNull(groupId);

        for (Booking b : series) {
            assertEquals(groupId, b.getRecurrenceGroupId());
            assertTrue(b.getStatus().isActive());
        }
    }

    @Test
    @DisplayName("FR5: Cascading cancellation of entire recurring series by recurrenceGroupId")
    void testCancelRecurringSeries() throws BookingConflictException {
        LocalDate start = LocalDate.now().plusDays(10);
        LocalDate until = LocalDate.now().plusDays(14);

        List<Booking> series = bookingService.createRecurringBooking(
                employeeAlice, lovelaceRoom, start, until,
                LocalTime.of(11, 0), LocalTime.of(12, 0),
                "Sprint Sync", new DailyRecurrenceStrategy()
        );

        String groupId = series.get(0).getRecurrenceGroupId();
        int cancelled = bookingService.cancelBookingSeries(groupId, employeeAlice);

        assertEquals(5, cancelled);
        for (Booking b : series) {
            Booking refreshed = bookingRepo.findById(b.getId()).orElseThrow();
            assertEquals(BookingStatus.CANCELLED, refreshed.getStatus());
            assertFalse(refreshed.isActive());
        }
    }
}
