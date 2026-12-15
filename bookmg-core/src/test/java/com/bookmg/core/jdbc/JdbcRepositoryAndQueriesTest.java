package com.bookmg.core.jdbc;

import com.bookmg.core.exception.BookingConflictException;
import com.bookmg.core.model.*;
import com.bookmg.core.repository.jdbc.JdbcAnalyticsDao;
import com.bookmg.core.repository.jdbc.JdbcBookingRepository;
import com.bookmg.core.repository.jdbc.JdbcResourceRepository;
import com.bookmg.core.repository.jdbc.JdbcUserRepository;
import com.bookmg.core.service.ApprovalService;
import com.bookmg.core.service.BookingService;
import com.bookmg.core.service.ResourceService;
import com.bookmg.core.service.UserService;
import com.bookmg.core.strategy.WeeklyRecurrenceStrategy;
import com.bookmg.core.util.DataInitializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("JDBC & PostgreSQL-Mode SQL Queries Integration Tests")
class JdbcRepositoryAndQueriesTest {

    private ConnectionManager connectionManager;
    private JdbcUserRepository userRepo;
    private JdbcResourceRepository resourceRepo;
    private JdbcBookingRepository bookingRepo;
    private JdbcAnalyticsDao analyticsDao;

    private UserService userService;
    private ResourceService resourceService;
    private BookingService bookingService;
    private ApprovalService approvalService;

    @BeforeEach
    void setup() {
        DatabaseConfig testConfig = new DatabaseConfig(
                "jdbc:h2:mem:bookmg_jdbc_test;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
                "sa",
                "",
                "org.h2.Driver"
        );
        connectionManager = new ConnectionManager(testConfig);
        new JdbcSchemaInitializer(connectionManager).initializeSchema();

        userRepo = new JdbcUserRepository(connectionManager);
        resourceRepo = new JdbcResourceRepository(connectionManager);
        bookingRepo = new JdbcBookingRepository(connectionManager);
        analyticsDao = new JdbcAnalyticsDao(connectionManager);

        bookingRepo.clear();
        resourceRepo.clear();
        userRepo.clear();

        DataInitializer.initialize(userRepo, resourceRepo);

        userService = new UserService(userRepo);
        resourceService = new ResourceService(resourceRepo);
        bookingService = new BookingService(bookingRepo, resourceService, userService);
        approvalService = new ApprovalService(bookingRepo);
    }

    @Test
    @DisplayName("DatabaseMetaData and connectivity check succeed")
    void testConnectionAndMetadata() {
        assertTrue(connectionManager.isReachable(2));
        Map<String, String> meta = connectionManager.getDatabaseMetadataSummary();
        assertTrue(meta.containsKey("Database Product"));
        assertEquals("true", meta.get("Supports Transactions"));
        assertEquals("true", meta.get("Supports Batch Updates"));
    }

    @Test
    @DisplayName("JdbcUserRepository supports CRUD, batch insert, and department/email queries")
    void testUserJdbcCrudAndBatch() {
        assertEquals(5, userRepo.count());
        assertTrue(userRepo.findByEmail("ALICE@BOOKMG.COM").isPresent());
        assertEquals(2, userRepo.findByDepartment("engineering").size());

        List<User> batchUsers = List.of(
                new Employee("USR-2001", "Nadia Test", "nadia@bookmg.com", "FINANCE"),
                new Manager("USR-2002", "Liam Lead", "liam@bookmg.com", "FINANCE")
        );
        int[] counts = userRepo.saveAllBatch(batchUsers);
        assertEquals(2, counts.length);
        assertEquals(7, userRepo.count());

        User nadia = userRepo.findById("USR-2001").orElseThrow();
        nadia.setDepartment("OPERATIONS");
        userRepo.save(nadia);
        assertEquals("OPERATIONS", userRepo.findById("USR-2001").orElseThrow().getDepartment());

        assertTrue(userRepo.deleteById("USR-2002"));
        assertFalse(userRepo.existsById("USR-2002"));
    }

    @Test
    @DisplayName("JdbcResourceRepository preserves MeetingRoom & Equipment polymorphism and dynamic SQL search")
    void testResourcePolymorphismAndDynamicSearch() {
        Resource turing = resourceRepo.findById("RES-1001").orElseThrow();
        assertInstanceOf(MeetingRoom.class, turing);
        assertEquals("201", ((MeetingRoom) turing).getRoomNumber());
        assertTrue(((MeetingRoom) turing).isVideoConferenceEnabled());

        Resource projector = resourceRepo.findById("RES-1005").orElseThrow();
        assertInstanceOf(Equipment.class, projector);
        assertEquals("SN-4K-9921", ((Equipment) projector).getSerialNumber());

        List<Resource> largeRooms = resourceRepo.searchResources(null, 20, null, null);
        assertEquals(2, largeRooms.size());

        List<Resource> campusBRooms = resourceRepo.searchResources(ResourceType.MEETING_ROOM, 10, "Campus B", false);
        assertEquals(1, campusBRooms.size());
        assertEquals("Turing Room", campusBRooms.get(0).getName());
    }

    @Test
    @DisplayName("JdbcBookingRepository performs JOIN hydration, interval conflict SQL, and NOT EXISTS availability")
    void testBookingJoinConflictAndAvailabilityQueries() throws BookingConflictException {
        LocalDate date = LocalDate.now().plusDays(3);
        Booking b1 = bookingService.createBooking("USR-1004", "RES-1001", date,
                LocalTime.of(10, 0), LocalTime.of(11, 0), "Architecture Review");
        assertEquals(BookingStatus.CONFIRMED, b1.getStatus());

        // Overlapping slot throws BookingConflictException via SQL overlap check
        assertThrows(BookingConflictException.class, () ->
                bookingService.createBooking("USR-1005", "RES-1001", date,
                        LocalTime.of(10, 30), LocalTime.of(11, 30), "Overlap Call"));

        // Contiguous boundary slot [11:00, 12:00) succeeds
        Booking b2 = bookingService.createBooking("USR-1005", "RES-1001", date,
                LocalTime.of(11, 0), LocalTime.of(12, 0), "Sales Sync");
        assertNotNull(b2.getId());

        // Availability anti-join excludes RES-1001 during 10:00 - 11:00
        List<Resource> freeAt10 = resourceRepo.findAvailableResources(date, LocalTime.of(10, 0), LocalTime.of(11, 0), 10);
        assertTrue(freeAt10.stream().noneMatch(r -> r.getId().equals("RES-1001")));
        assertTrue(freeAt10.stream().anyMatch(r -> r.getId().equals("RES-1002")));

        // Verify 3-table JOIN hydration
        List<Booking> aliceBookings = bookingService.getBookingsForUser("USR-1004");
        assertEquals(1, aliceBookings.size());
        assertEquals("Alice Developer", aliceBookings.get(0).getUser().getName());
        assertEquals("Turing Room", aliceBookings.get(0).getResource().getName());
    }

    @Test
    @DisplayName("Transaction rollback restores database state when an error occurs inside executeInTransaction")
    void testTransactionRollbackAtomicity() {
        long initialCount = userRepo.count();
        assertThrows(DatabaseException.class, () ->
                connectionManager.executeInTransaction(conn -> {
                    try (var stmt = conn.prepareStatement(
                            "INSERT INTO users (id, name, email, department, role, active) VALUES (?, ?, ?, ?, ?, ?)")) {
                        stmt.setString(1, "USR-3001");
                        stmt.setString(2, "Temp User");
                        stmt.setString(3, "temp@bookmg.com");
                        stmt.setString(4, "IT");
                        stmt.setString(5, "ROLE_EMPLOYEE");
                        stmt.setBoolean(6, true);
                        stmt.executeUpdate();
                    }
                    // Duplicate email violates UNIQUE constraint and must roll back USR-3001 too
                    try (var stmt = conn.prepareStatement(
                            "INSERT INTO users (id, name, email, department, role, active) VALUES (?, ?, ?, ?, ?, ?)")) {
                        stmt.setString(1, "USR-3002");
                        stmt.setString(2, "Duplicate Email");
                        stmt.setString(3, "temp@bookmg.com");
                        stmt.setString(4, "IT");
                        stmt.setString(5, "ROLE_EMPLOYEE");
                        stmt.setBoolean(6, true);
                        stmt.executeUpdate();
                    }
                    return null;
                })
        );
        assertEquals(initialCount, userRepo.count());
        assertFalse(userRepo.existsById("USR-3001"));
    }

    @Test
    @DisplayName("Recurring series Savepoint batching, approval workflow, and SQL Analytics queries work end-to-end")
    void testRecurringSeriesApprovalsAndAnalyticsQueries() throws BookingConflictException {
        LocalDate start = LocalDate.now().plusDays(2);
        User alice = userService.getUserById("USR-1004").orElseThrow();
        User bob = userService.getUserById("USR-1002").orElseThrow();
        Resource turing = resourceService.getResourceById("RES-1001");
        Resource boardroom = resourceService.getResourceById("RES-1003");

        // 3 weekly bookings via Savepoint + batch
        List<Booking> series = bookingService.createRecurringBooking(
                alice, turing, start, start.plusWeeks(2),
                LocalTime.of(9, 0), LocalTime.of(10, 0),
                "Weekly Standup", new WeeklyRecurrenceStrategy()
        );
        assertEquals(3, series.size());

        // Restricted room booking transitions to PENDING_APPROVAL then CONFIRMED
        Booking pending = bookingService.createBooking(
                alice, boardroom, start.plusDays(1),
                LocalTime.of(14, 0), LocalTime.of(16, 0),
                "Quarterly Board Review"
        );
        assertEquals(BookingStatus.PENDING_APPROVAL, pending.getStatus());
        approvalService.approveBooking(pending.getId(), bob);
        assertEquals(BookingStatus.CONFIRMED, bookingRepo.findById(pending.getId()).orElseThrow().getStatus());

        // Aggregate SQL report: GROUP BY + HAVING + EXTRACT(EPOCH)
        List<JdbcAnalyticsDao.DepartmentReportRow> deptReport = analyticsDao.getDepartmentUtilizationReport();
        assertEquals(1, deptReport.size());
        assertEquals("ENGINEERING", deptReport.get(0).department());
        assertEquals(4, deptReport.get(0).totalBookings());
        assertEquals(5.0, deptReport.get(0).totalHoursBooked(), 0.01);

        // LEFT JOIN resource ranking includes all 5 seeded resources
        List<JdbcAnalyticsDao.ResourceUtilizationRow> resRanking = analyticsDao.getResourceUtilizationRanking();
        assertEquals(5, resRanking.size());
        assertEquals("RES-1001", resRanking.get(0).resourceId());

        // ResultSetMetaData dynamic query
        List<Map<String, Object>> dynamicRows = analyticsDao.executeDynamicSelect(
                "SELECT id, status FROM bookings ORDER BY id ASC");
        assertEquals(4, dynamicRows.size());
        assertTrue(dynamicRows.get(0).containsKey("id"));
        assertTrue(dynamicRows.get(0).containsKey("status"));
    }
}
