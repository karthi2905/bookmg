package com.bookmg.core;

import com.bookmg.core.exception.UnauthorizedBookingException;
import com.bookmg.core.model.*;
import com.bookmg.core.repository.InMemoryRepository;
import com.bookmg.core.service.ApprovalService;
import com.bookmg.core.service.BookingService;
import com.bookmg.core.service.ResourceService;
import com.bookmg.core.service.UserService;
import com.bookmg.core.util.DataInitializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Queue;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Day 7 — Collections (List, Set, Queue) & FR1–FR3 Implementation")
class Day7CollectionsAndFr1To3Test {

    private InMemoryRepository<User> userRepo;
    private InMemoryRepository<Resource> resourceRepo;
    private InMemoryRepository<Booking> bookingRepo;

    private UserService userService;
    private ResourceService resourceService;
    private BookingService bookingService;
    private ApprovalService approvalService;

    private Admin adminCharlie;
    private Employee employeeAlice;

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

        adminCharlie = (Admin) userRepo.findById("USR-1001").orElseThrow();
        employeeAlice = (Employee) userRepo.findById("USR-1004").orElseThrow();
    }

    // =========================================================================
    // FR1: User Authentication, RBAC & Set Uniqueness
    // =========================================================================

    @Test
    @DisplayName("FR1: Registering user with unique email succeeds and updates Set")
    void testRegisterUserUniqueEmail() {
        User bob = User.of("Bob Tester", "bob.tester@bookmg.com", Role.ROLE_EMPLOYEE, "ENGINEERING");
        User registered = userService.registerUser(bob);

        assertNotNull(registered.getId());
        assertEquals("bob.tester@bookmg.com", registered.getEmail());
        assertTrue(userService.getRegisteredEmails().contains("bob.tester@bookmg.com"));
    }

    @Test
    @DisplayName("FR1: Registering duplicate email is rejected via Set enforcement")
    void testRegisterDuplicateEmailThrowsException() {
        // "alice@bookmg.com" is already seeded in DataInitializer
        User duplicate = User.of("Alice Clone", "alice@bookmg.com", Role.ROLE_EMPLOYEE, "MARKETING");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                userService.registerUser(duplicate));

        assertTrue(ex.getMessage().contains("already registered"));
    }

    @Test
    @DisplayName("FR1: Active user session can be queried and updated")
    void testActiveUserSession() {
        userService.setActiveUser(employeeAlice);
        assertEquals("USR-1004", userService.getActiveUser().getId());
        assertEquals(4, userService.getActiveUser().getMaxBookingHours());
        assertFalse(userService.getActiveUser().canApproveBookings());

        userService.setActiveUser(adminCharlie);
        assertEquals("USR-1001", userService.getActiveUser().getId());
        assertEquals(24, userService.getActiveUser().getMaxBookingHours());
        assertTrue(userService.getActiveUser().canApproveBookings());
    }

    // =========================================================================
    // FR2: Resource Catalog & Asset Management (Admin RBAC Check)
    // =========================================================================

    @Test
    @DisplayName("FR2: Admin can add new resources to catalog List")
    void testAdminCanAddResource() {
        int initialCount = resourceService.getAllResources().size();

        MeetingRoom newRoom = new MeetingRoom("Grace Hopper Lab", ResourceType.MEETING_ROOM, 14,
                "Campus C - Floor 1", false, "104", true);
        Resource added = resourceService.addResource(newRoom, adminCharlie);

        assertNotNull(added.getId());
        assertEquals(initialCount + 1, resourceService.getAllResources().size());
        assertEquals("Grace Hopper Lab", resourceService.getResourceById(added.getId()).getName());
    }

    @Test
    @DisplayName("FR2: Standard employee cannot add resources (throws UnauthorizedBookingException)")
    void testNonAdminCannotAddResource() {
        MeetingRoom newRoom = new MeetingRoom("Unauthorized Lab", ResourceType.MEETING_ROOM, 10,
                "Campus X", false, "999", false);

        assertThrows(UnauthorizedBookingException.class, () ->
                resourceService.addResource(newRoom, employeeAlice));
    }

    @Test
    @DisplayName("FR2: Admin can decommission existing resource")
    void testAdminCanDeleteResource() {
        Resource room = resourceService.getResourceById("RES-1001");
        boolean deleted = resourceService.deleteResource(room.getId(), adminCharlie);

        assertTrue(deleted);
        assertFalse(resourceRepo.existsById("RES-1001"));
    }

    // =========================================================================
    // FR3: Dynamic Resource Search & Multi-Criteria Filtering
    // =========================================================================

    @Test
    @DisplayName("FR3: Dynamic filter by ResourceType and Minimum Capacity")
    void testDynamicFilterByTypeAndCapacity() {
        // Filter meeting rooms with capacity >= 10
        List<Resource> results = resourceService.searchResources(ResourceType.MEETING_ROOM, 10, null, null);

        assertFalse(results.isEmpty());
        for (Resource r : results) {
            assertEquals(ResourceType.MEETING_ROOM, r.getType());
            assertTrue(r.getCapacity() >= 10);
        }
    }

    @Test
    @DisplayName("FR3: Dynamic filter by Location keyword and Restriction flag")
    void testDynamicFilterByLocationAndRestriction() {
        // Search campus B open resources
        List<Resource> results = resourceService.searchResources(null, null, "Campus B", false);

        assertFalse(results.isEmpty());
        for (Resource r : results) {
            assertTrue(r.getLocation().contains("Campus B"));
            assertFalse(r.isRestricted());
        }
    }

    @Test
    @DisplayName("Day 7: Set returns unique locations and unique resource types")
    void testSetUniqueLocationsAndTypes() {
        Set<String> locations = resourceService.getUniqueLocations();
        Set<ResourceType> types = resourceService.getUniqueResourceTypes();

        assertNotNull(locations);
        assertNotNull(types);
        assertTrue(locations.size() >= 3);
        assertTrue(types.contains(ResourceType.MEETING_ROOM));
        assertTrue(types.contains(ResourceType.AV_EQUIPMENT));
    }

    // =========================================================================
    // Day 7: Waitlist Queue Implementation
    // =========================================================================

    @Test
    @DisplayName("Day 7: Queue stores waitlisted reservations in FIFO sequence")
    void testWaitlistQueueFifo() {
        Resource res = resourceService.getResourceById("RES-1001");
        LocalDate date = LocalDate.now().plusDays(2);

        Booking b1 = new Booking(employeeAlice, res, date, LocalTime.of(10, 0), LocalTime.of(11, 0), "Waitlist 1");
        Booking b2 = new Booking(adminCharlie, res, date, LocalTime.of(10, 0), LocalTime.of(11, 0), "Waitlist 2");

        bookingService.addToWaitlist(b1);
        bookingService.addToWaitlist(b2);

        assertEquals(2, bookingService.getWaitlistSize());

        Queue<Booking> queue = bookingService.getWaitlistQueue();
        assertEquals(b1.getId(), queue.poll().getId(), "First in must be first out");
        assertEquals(b2.getId(), queue.poll().getId(), "Second in must be second out");
    }
}
