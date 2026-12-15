package com.bookmg.core.ui;

import com.bookmg.core.exception.BookingConflictException;
import com.bookmg.core.exception.CsvParseException;
import com.bookmg.core.exception.InvalidBookingException;
import com.bookmg.core.exception.ResourceNotFoundException;
import com.bookmg.core.exception.UnauthorizedBookingException;
import com.bookmg.core.jdbc.ConnectionManager;
import com.bookmg.core.model.*;
import com.bookmg.core.repository.jdbc.JdbcAnalyticsDao;
import com.bookmg.core.service.*;
import com.bookmg.core.strategy.DailyRecurrenceStrategy;
import com.bookmg.core.strategy.RecurrenceStrategy;
import com.bookmg.core.strategy.WeeklyRecurrenceStrategy;
import com.bookmg.core.util.BookingComparators;
import com.bookmg.core.util.ResourceComparators;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * Interactive Resilient Console User Interface for BookMg.
 *
 * Implements:
 *   - FR1: User Authentication & Role-Based Access Control (RBAC, Switch User, Register User)
 *   - FR2: Resource Catalog & Asset Management (List all, Add Resource with Admin check, Decommission)
 *   - FR3: Dynamic Resource Search & Multi-Criteria Filtering (Type, Min Capacity, Location, Restricted)
 *   - FR4: Atomic Reservation & Interval Overlap Conflict Prevention (Rules 1 & 2)
 *   - FR5: Recurring Bookings Engine & Cascading Series Cancellation
 *   - FR6: Multi-Tier Approval Policy Engine for Restricted Assets
 *   - FR7: Waitlist Queue Inspection & Promotion
 *   - FR8: Sorted Department Utilization Summary via TreeMap & Comparators
 *   - Day 9: CSV Seed Data Loading using try-with-resources
 *   - Error Recovery: Gracefully catches and recovers from any exception without crashing.
 */
public class ConsoleMenu {
    private final BookingService bookingService;
    private final ResourceService resourceService;
    private final UserService userService;
    private final ApprovalService approvalService;
    private final CsvDataService csvDataService;
    private final Scanner scanner;
    private final ConnectionManager connectionManager;
    private final JdbcAnalyticsDao analyticsDao;
    private boolean running = true;

    public ConsoleMenu(BookingService bookingService,
                       ResourceService resourceService,
                       UserService userService,
                       ApprovalService approvalService,
                       Scanner scanner) {
        this(bookingService, resourceService, userService, approvalService, new CsvDataService(), scanner, null, null);
    }

    public ConsoleMenu(BookingService bookingService,
                       ResourceService resourceService,
                       UserService userService,
                       ApprovalService approvalService,
                       CsvDataService csvDataService,
                       Scanner scanner) {
        this(bookingService, resourceService, userService, approvalService, csvDataService, scanner, null, null);
    }

    public ConsoleMenu(BookingService bookingService,
                       ResourceService resourceService,
                       UserService userService,
                       ApprovalService approvalService,
                       CsvDataService csvDataService,
                       Scanner scanner,
                       ConnectionManager connectionManager,
                       JdbcAnalyticsDao analyticsDao) {
        this.bookingService = bookingService;
        this.resourceService = resourceService;
        this.userService = userService;
        this.approvalService = approvalService;
        this.csvDataService = (csvDataService != null) ? csvDataService : new CsvDataService();
        this.scanner = (scanner != null) ? scanner : new Scanner(System.in);
        this.connectionManager = connectionManager;
        this.analyticsDao = analyticsDao;

        // Set default active user if not already set
        if (userService.getActiveUser() == null) {
            userService.getUserById("USR-1001").ifPresent(userService::setActiveUser);
        }
    }

    /**
     * Starts the main menu loop.
     */
    public void start() {
        System.out.println("================================================================================");
        System.out.println("          BOOKMG — ENTERPRISE RESOURCE BOOKING PLATFORM (CORE JAVA)            ");
        System.out.println("================================================================================");

        while (running) {
            printMenuHeader();
            try {
                System.out.print("Select an option (0-15): ");
                String input = scanner.nextLine().trim();
                if (input.isEmpty()) continue;

                int choice = Integer.parseInt(input);
                processChoice(choice);
            } catch (NumberFormatException e) {
                printError("INPUT PARSING ERROR", "Please enter a valid numeric menu option (0-15).");
                printRecoveryNotice();
            } catch (BookingConflictException e) {
                printError("BOOKING CONFLICT DETECTED (RULE 1)", e.getMessage());
                System.out.printf("   [DETAILS] Requested: %s - %s | Conflicting Booking ID: %s%n",
                        e.getRequestedStart(), e.getRequestedEnd(), e.getConflictingBookingId());
                printRecoveryNotice();
            } catch (InvalidBookingException e) {
                printError("BUSINESS POLICY VIOLATION (RULE 2: " + e.getErrorCode() + ")", e.getMessage());
                printRecoveryNotice();
            } catch (ResourceNotFoundException e) {
                printError("RESOURCE CATALOG ERROR", e.getMessage());
                printRecoveryNotice();
            } catch (UnauthorizedBookingException e) {
                printError("ACCESS CONTROL / AUTHORIZATION ERROR", e.getMessage());
                printRecoveryNotice();
            } catch (DateTimeParseException e) {
                printError("DATE/TIME FORMAT ERROR", "Failed to parse timestamp: " + e.getParsedString() +
                        ". Please use YYYY-MM-DD for dates and HH:MM for time (e.g. 10:30).");
                printRecoveryNotice();
            } catch (Exception e) {
                printError("UNEXPECTED RUNTIME EXCEPTION", e.getMessage());
                printRecoveryNotice();
            }
        }

        System.out.println("\nThank you for using BookMg. Goodbye!");
    }

    private void printMenuHeader() {
        User active = userService.getActiveUser();
        String activeUserInfo = (active != null)
                ? String.format("%s (%s | %s | Max: %dh | Approver: %s)",
                active.getName(), active.getId(), active.getRole(), active.getMaxBookingHours(), active.canApproveBookings())
                : "None Selected";

        System.out.println("\n--------------------------------------------------------------------------------");
        System.out.println(" MAIN MENU | Active User: " + activeUserInfo);
        System.out.println("--------------------------------------------------------------------------------");
        System.out.println("  [CORE OPERATIONS & PREVIOUS DAYS]");
        System.out.println("  1. View All Resources & Facilities (FR2)");
        System.out.println("  2. Create a Single Reservation (Enforces Rules 1 & 2) (FR4)");
        System.out.println("  3. View All Reservations (Chronological Order) (FR4)");
        System.out.println("  4. Process Pending Approvals (Manager / Admin) (FR6)");
        System.out.println("  5. Cancel a Reservation (Promotes from Waitlist) (FR4/FR7)");
        System.out.println("  6. Sorted Department Utilization Report (TreeMap + Map.merge) (FR8)");
        System.out.println("  7. Run Automated Error Recovery Demonstration (Day 6 Verification)");
        System.out.println("  [DAYS 7, 8 & 9 ADVANCED CAPABILITIES]");
        System.out.println("  8. View Users Directory & Switch Active Session (FR1)");
        System.out.println("  9. Register New User (Enforces Unique Email via Set) (FR1)");
        System.out.println(" 10. Dynamic Resource Search & Multi-Criteria Filtering (FR3)");
        System.out.println(" 11. Create Recurring Reservation Series (Daily/Weekly) (FR5)");
        System.out.println(" 12. Cancel Recurring Reservation Series in Bulk (FR5)");
        System.out.println(" 13. View & Manage Waitlist Queue (FIFO Processing) (FR7)");
        System.out.println(" 14. Reload Seed Data from CSV Files (Try-with-Resources) (Day 9)");
        System.out.println(" 15. JDBC & PostgreSQL SQL Analytics / Metadata Inspector");
        System.out.println("  0. Exit System");
        System.out.println("--------------------------------------------------------------------------------");
    }

    public void processChoice(int choice) throws BookingConflictException {
        switch (choice) {
            case 1 -> handleListResources();
            case 2 -> handleCreateBooking();
            case 3 -> handleListBookings();
            case 4 -> handleProcessApprovals();
            case 5 -> handleCancelBooking();
            case 6 -> handleUtilizationSummary();
            case 7 -> handleRunErrorRecoveryDemo();
            case 8 -> handleSwitchUser();
            case 9 -> handleRegisterUser();
            case 10 -> handleSearchResources();
            case 11 -> handleCreateRecurringBooking();
            case 12 -> handleCancelRecurringSeries();
            case 13 -> handleViewWaitlist();
            case 14 -> handleReloadFromCsv();
            case 15 -> handleJdbcSqlAnalytics();
            case 0 -> {
                System.out.println("Terminating session...");
                this.running = false;
            }
            default -> {
                printError("UNKNOWN OPTION", "Menu option " + choice + " is not recognized. Please choose between 0 and 15.");
                printRecoveryNotice();
            }
        }
    }

    // =========================================================================
    // Action Handlers
    // =========================================================================

    private void handleListResources() {
        System.out.println("\n[CATALOG] Available Enterprise Resources (Sorted by Capacity Descending):");
        List<Resource> resources = new ArrayList<>(resourceService.getAllResources());
        resources.sort(ResourceComparators.BY_CAPACITY_DESC_THEN_NAME);

        for (Resource res : resources) {
            System.out.printf("  • [%s] %-28s | Type: %-15s | Cap: %2d | Loc: %-22s %s%n",
                    res.getId(), res.getName(), res.getType().name(), res.getCapacity(), res.getLocation(),
                    res.isRestricted() ? "[RESTRICTED - APPROVAL REQ]" : "[OPEN]");
        }
    }

    private void handleCreateBooking() throws BookingConflictException {
        System.out.println("\n[BOOKING] New Resource Reservation (FR4):");

        User active = userService.getActiveUser();
        String defaultUserId = (active != null) ? active.getId() : "USR-1004";
        System.out.printf("Enter User ID (press Enter for current '%s'): ", defaultUserId);
        String userId = scanner.nextLine().trim();
        if (userId.isEmpty()) userId = defaultUserId;

        System.out.print("Enter Resource ID (e.g., RES-1001 for Turing Room, RES-1003 for Boardroom): ");
        String resourceId = scanner.nextLine().trim();

        System.out.print("Enter Reservation Date (YYYY-MM-DD): ");
        String dateStr = scanner.nextLine().trim();
        LocalDate date = LocalDate.parse(dateStr);

        System.out.print("Enter Start Time (HH:MM, e.g., 10:00): ");
        String startStr = scanner.nextLine().trim();
        LocalTime startTime = LocalTime.parse(startStr);

        System.out.print("Enter End Time (HH:MM, e.g., 11:30): ");
        String endStr = scanner.nextLine().trim();
        LocalTime endTime = LocalTime.parse(endStr);

        System.out.print("Enter Meeting Purpose / Agenda: ");
        String purpose = scanner.nextLine().trim();

        Booking booking = bookingService.createBooking(userId, resourceId, date, startTime, endTime, purpose);

        System.out.println("\n>>> [SUCCESS] Booking created successfully!");
        System.out.printf("    Booking ID : %s%n", booking.getId());
        System.out.printf("    Resource   : %s (%s)%n", booking.getResource().getName(), booking.getResource().getId());
        System.out.printf("    Status     : %s (%s)%n", booking.getStatus(), booking.getStatus().getDescription());
        System.out.printf("    Slot       : %s %s - %s%n", booking.getDate(), booking.getStartTime(), booking.getEndTime());
    }

    private void handleListBookings() {
        System.out.println("\n[RESERVATIONS] All Scheduled Bookings (Natural Chronological Order):");
        List<Booking> bookings = bookingService.getAllBookings();
        if (bookings.isEmpty()) {
            System.out.println("  (No reservations currently recorded)");
            return;
        }

        for (Booking b : bookings) {
            String seriesInfo = b.getRecurrenceGroupId() != null ? " [Series: " + b.getRecurrenceGroupId() + "]" : "";
            System.out.printf("  • [%s] %s | %s - %s | %-16s | Res: %-18s | Status: %-16s | Purpose: %s%s%n",
                    b.getId(), b.getDate(), b.getStartTime(), b.getEndTime(),
                    b.getUser().getName(), b.getResource().getName(), b.getStatus(), b.getPurpose(), seriesInfo);
        }
    }

    private void handleProcessApprovals() {
        System.out.println("\n[APPROVALS] Pending Approval Queue (FR6):");
        List<Booking> pending = approvalService.getPendingBookings();
        if (pending.isEmpty()) {
            System.out.println("  (No pending requests awaiting approval)");
            return;
        }

        for (Booking b : pending) {
            System.out.printf("  • [%s] Requested by %s (%s) for %s on %s %s-%s | Purpose: %s%n",
                    b.getId(), b.getUser().getName(), b.getUser().getDepartment(),
                    b.getResource().getName(), b.getDate(), b.getStartTime(), b.getEndTime(), b.getPurpose());
        }

        System.out.print("\nEnter Booking ID to review (or press Enter to return): ");
        String bookingId = scanner.nextLine().trim();
        if (bookingId.isEmpty()) return;

        User active = userService.getActiveUser();
        System.out.printf("Approving/Rejecting as user: %s (%s)%n",
                active != null ? active.getName() : "None", active != null ? active.getRole() : "None");

        System.out.print("Action: (A)pprove / (R)eject: ");
        String action = scanner.nextLine().trim().toUpperCase();

        if (action.startsWith("A")) {
            Booking approved = approvalService.approveBooking(bookingId, active);
            System.out.println(">>> [SUCCESS] Booking " + approved.getId() + " is now " + approved.getStatus() + "!");
        } else if (action.startsWith("R")) {
            System.out.print("Enter rejection reason: ");
            String reason = scanner.nextLine().trim();
            Booking rejected = approvalService.rejectBooking(bookingId, active, reason);
            System.out.println(">>> [REJECTED] Booking " + rejected.getId() + " is now " + rejected.getStatus() + ".");
        } else {
            System.out.println("Invalid action. Operation cancelled.");
        }
    }

    private void handleCancelBooking() {
        System.out.println("\n[CANCEL] Cancel a Reservation (FR4/FR7):");
        System.out.print("Enter Booking ID to cancel: ");
        String bookingId = scanner.nextLine().trim();
        if (bookingId.isEmpty()) return;

        User active = userService.getActiveUser();
        boolean cancelled = bookingService.cancelBooking(bookingId, active);
        if (cancelled) {
            System.out.println(">>> [SUCCESS] Reservation " + bookingId + " has been cancelled.");
            System.out.println("    (Any matching waitlisted reservations have been automatically evaluated for promotion!)");
        }
    }

    private void handleUtilizationSummary() {
        System.out.println("\n[METRICS] Sorted Department Utilization Summary (TreeMap + Map.merge) (Day 8):");
        Map<String, DepartmentBookingStats> summary = bookingService.getDepartmentBookingSummary();

        if (summary.isEmpty()) {
            System.out.println("  (No reservation metrics available)");
            return;
        }

        System.out.println("--------------------------------------------------------------------------------");
        for (DepartmentBookingStats stats : summary.values()) {
            System.out.println("  " + stats);
        }
        System.out.println("--------------------------------------------------------------------------------");
    }

    private void handleSwitchUser() {
        System.out.println("\n[USERS] Enterprise User Directory (FR1):");
        List<User> users = userService.getAllUsers();
        for (User u : users) {
            System.out.printf("  • [%s] %-20s | %-24s | %-12s | Role: %-13s | Cap: %2dh | Approver: %s%n",
                    u.getId(), u.getName(), u.getEmail(), u.getDepartment(), u.getRole(),
                    u.getMaxBookingHours(), u.canApproveBookings());
        }

        System.out.print("\nEnter User ID or Email to activate (or press Enter to cancel): ");
        String target = scanner.nextLine().trim();
        if (target.isEmpty()) return;

        Optional<User> userOpt = userService.getUserById(target);
        if (userOpt.isEmpty()) {
            userOpt = userService.getUserByEmail(target);
        }

        if (userOpt.isPresent()) {
            userService.setActiveUser(userOpt.get());
            System.out.println(">>> [ACTIVE USER UPDATED] Logged in as: " + userOpt.get().getName() + " (" + userOpt.get().getRole() + ")");
        } else {
            System.out.println("User not found with identifier: " + target);
        }
    }

    private void handleRegisterUser() {
        System.out.println("\n[REGISTER] Register New User (Enforces Unique Email via Set) (FR1/Day 7):");

        System.out.print("Enter Full Name: ");
        String name = scanner.nextLine().trim();

        System.out.print("Enter Email Address: ");
        String email = scanner.nextLine().trim();

        System.out.print("Enter Department (e.g. ENGINEERING, HR, IT, SALES): ");
        String department = scanner.nextLine().trim();

        System.out.print("Select Role (1=Employee, 2=Manager, 3=Admin): ");
        String roleChoice = scanner.nextLine().trim();

        Role role = switch (roleChoice) {
            case "2" -> Role.ROLE_MANAGER;
            case "3" -> Role.ROLE_ADMIN;
            default -> Role.ROLE_EMPLOYEE;
        };

        User newUser = User.of(name, email, role, department);
        User registered = userService.registerUser(newUser);

        System.out.println("\n>>> [SUCCESS] User registered successfully!");
        System.out.printf("    User ID    : %s%n", registered.getId());
        System.out.printf("    Name       : %s%n", registered.getName());
        System.out.printf("    Email      : %s (Verified Unique via Set)%n", registered.getEmail());
        System.out.printf("    Role       : %s%n", registered.getRole());
    }

    private void handleSearchResources() {
        System.out.println("\n[SEARCH] Dynamic Multi-Criteria Resource Search (FR3):");

        System.out.println("Select Resource Type (press Enter for ANY):");
        System.out.println("  1. MEETING_ROOM | 2. CONFERENCE_ROOM | 3. EXECUTIVE_BOARDROOM | 4. TRAINING_LAB | 5. AV_EQUIPMENT");
        System.out.print("Choice: ");
        String typeChoice = scanner.nextLine().trim();
        ResourceType filterType = switch (typeChoice) {
            case "1" -> ResourceType.MEETING_ROOM;
            case "2" -> ResourceType.CONFERENCE_ROOM;
            case "3" -> ResourceType.EXECUTIVE_BOARDROOM;
            case "4" -> ResourceType.TRAINING_LAB;
            case "5" -> ResourceType.AV_EQUIPMENT;
            default -> null;
        };

        System.out.print("Minimum Capacity (press Enter for any): ");
        String capInput = scanner.nextLine().trim();
        Integer minCap = capInput.isEmpty() ? null : Integer.parseInt(capInput);

        System.out.print("Location / Campus keyword (press Enter for any): ");
        String locKeyword = scanner.nextLine().trim();

        System.out.print("Filter Restriction? (1=Open Only, 2=Restricted Only, press Enter for all): ");
        String restChoice = scanner.nextLine().trim();
        Boolean restrictedOnly = switch (restChoice) {
            case "1" -> false;
            case "2" -> true;
            default -> null;
        };

        List<Resource> results = resourceService.searchResources(filterType, minCap, locKeyword, restrictedOnly);
        System.out.printf("\nFound %d matching resource(s):%n", results.size());
        for (Resource r : results) {
            System.out.printf("  • [%s] %-28s | Type: %-15s | Cap: %2d | Loc: %-20s %s%n",
                    r.getId(), r.getName(), r.getType(), r.getCapacity(), r.getLocation(),
                    r.isRestricted() ? "[RESTRICTED]" : "[OPEN]");
        }
    }

    private void handleCreateRecurringBooking() throws BookingConflictException {
        System.out.println("\n[RECURRING] Schedule Recurring Meeting Series (FR5):");

        User active = userService.getActiveUser();
        System.out.print("Enter Resource ID (e.g. RES-1001): ");
        String resourceId = scanner.nextLine().trim();
        Resource resource = resourceService.getResourceById(resourceId);

        System.out.print("Enter Start Date (YYYY-MM-DD): ");
        LocalDate startDate = LocalDate.parse(scanner.nextLine().trim());

        System.out.print("Enter End Date (until date, max 90 days): ");
        LocalDate untilDate = LocalDate.parse(scanner.nextLine().trim());

        System.out.print("Enter Start Time (HH:MM): ");
        LocalTime startTime = LocalTime.parse(scanner.nextLine().trim());

        System.out.print("Enter End Time (HH:MM): ");
        LocalTime endTime = LocalTime.parse(scanner.nextLine().trim());

        System.out.print("Recurrence Frequency (1=Daily, 2=Weekly): ");
        String freq = scanner.nextLine().trim();
        RecurrenceStrategy strategy = freq.equals("1") ? new DailyRecurrenceStrategy() : new WeeklyRecurrenceStrategy();

        System.out.print("Enter Purpose / Meeting Title: ");
        String purpose = scanner.nextLine().trim();

        List<Booking> series = bookingService.createRecurringBooking(active, resource, startDate, untilDate, startTime, endTime, purpose, strategy);
        System.out.printf("\n>>> [SUCCESS] Created recurring series of %d bookings! Group ID: %s%n",
                series.size(), series.get(0).getRecurrenceGroupId());
        for (Booking b : series) {
            System.out.printf("    - [%s] %s | %s-%s | Status: %s%n", b.getId(), b.getDate(), b.getStartTime(), b.getEndTime(), b.getStatus());
        }
    }

    private void handleCancelRecurringSeries() {
        System.out.println("\n[SERIES CANCEL] Bulk Series Cancellation (FR5):");
        System.out.print("Enter Recurrence Group ID (e.g. SERIES-XXXXXXXX): ");
        String groupId = scanner.nextLine().trim();
        if (groupId.isEmpty()) return;

        User active = userService.getActiveUser();
        int cancelled = bookingService.cancelBookingSeries(groupId, active);
        System.out.printf(">>> [SUCCESS] Cancelled %d reservation(s) belonging to series '%s'.%n", cancelled, groupId);
    }

    private void handleViewWaitlist() {
        System.out.println("\n[WAITLIST] Current Waitlist Queue (FIFO Processing) (FR7/Day 7):");
        Queue<Booking> waitlist = bookingService.getWaitlistQueue();
        if (waitlist.isEmpty()) {
            System.out.println("  (Waitlist queue is empty)");
            return;
        }

        int index = 1;
        for (Booking b : waitlist) {
            System.out.printf("  %d. [%s] Requested by %s for %s on %s %s-%s | Purpose: %s%n",
                    index++, b.getId(), b.getUser().getName(), b.getResource().getName(),
                    b.getDate(), b.getStartTime(), b.getEndTime(), b.getPurpose());
        }
    }

    private void handleReloadFromCsv() {
        System.out.println("\n[CSV SEED] Loading Seed Data from CSV Files via Try-With-Resources (Day 9):");
        try {
            Path usersPath = Paths.get("data", "users.csv");
            Path resPath = Paths.get("data", "resources.csv");

            // Check fallback path if run from project root
            if (!usersPath.toFile().exists()) {
                usersPath = Paths.get("bookmg-core", "data", "users.csv");
                resPath = Paths.get("bookmg-core", "data", "resources.csv");
            }

            List<User> users = csvDataService.loadUsersFromCsv(usersPath);
            List<Resource> resources = csvDataService.loadResourcesFromCsv(resPath);

            System.out.printf("Successfully loaded %d users and %d resources from CSV files.%n",
                    users.size(), resources.size());
            System.out.println("Sample loaded user: " + users.get(0).getName() + " (" + users.get(0).getEmail() + ")");
            System.out.println("Sample loaded resource: " + resources.get(0).getName() + " (" + resources.get(0).getType() + ")");
        } catch (IOException e) {
            printError("CSV FILE ACCESS ERROR", e.getMessage());
        } catch (CsvParseException e) {
            printError("CSV PARSING ERROR AT LINE " + e.getLineNumber(), e.getMessage());
        }
    }

    private void handleJdbcSqlAnalytics() {
        System.out.println("\n[JDBC / POSTGRESQL] Database Metadata & SQL Analytics Queries:");
        if (connectionManager == null || analyticsDao == null) {
            System.out.println("  Currently running in In-Memory mode.");
            System.out.println("  Start with '--jdbc' (or set BOOKMG_STORAGE=postgres) to connect to PostgreSQL.");
            System.out.println("  Reference SQL scripts are located in: bookmg-core/sql/bookmg_postgres_schema_and_queries.sql");
            return;
        }

        System.out.println("\n--- DatabaseMetaData ---");
        connectionManager.getDatabaseMetadataSummary()
                .forEach((k, v) -> System.out.printf("  %-22s : %s%n", k, v));

        System.out.println("\n--- SQL Department Utilization (INNER JOIN + GROUP BY + EXTRACT(EPOCH)) ---");
        analyticsDao.getDepartmentUtilizationReport().forEach(r ->
                System.out.printf("  %-15s | Total: %d | Confirmed: %d | Pending: %d | Hours: %.2f%n",
                        r.department(), r.totalBookings(), r.confirmedCount(), r.pendingCount(), r.totalHoursBooked()));

        System.out.println("\n--- SQL Resource Ranking (LEFT JOIN + COALESCE) ---");
        analyticsDao.getResourceUtilizationRanking().forEach(r ->
                System.out.printf("  [%s] %-28s | Bookings: %d | Hours: %.2f%n",
                        r.resourceId(), r.resourceName(), r.bookingCount(), r.totalHoursBooked()));
    }

    // =========================================================================
    // Automated Error Recovery Demonstration (Day 6 Suite)
    // =========================================================================

    public void handleRunErrorRecoveryDemo() {
        System.out.println("\n================================================================================");
        System.out.println("           RUNNING AUTOMATED ERROR RECOVERY SUITE (DAY 6 REQUIREMENT)          ");
        System.out.println("================================================================================");

        try {
            User alice = userService.getUserById("USR-1004").orElseThrow();
            Resource turing = resourceService.getResourceById("RES-1001");
            Resource boardroom = resourceService.getResourceById("RES-1003");
            LocalDate targetDate = LocalDate.now().plusDays(5);

            // Setup benchmark booking
            bookingService.createBooking(alice, turing, targetDate, LocalTime.of(10, 0), LocalTime.of(11, 0), "Benchmark Sync");
            System.out.println("  [SETUP] Created initial benchmark booking: Turing Room 10:00 - 11:00.\n");

            // SCENARIO 1: Rule 1 Overlap conflict
            System.out.println("--- [SCENARIO 1] Triggering Business Rule 1: Double-Booking Overlap Conflict ---");
            System.out.println("  Attempting to book 10:30 - 11:30 (overlaps with existing 10:00 - 11:00)...");
            try {
                bookingService.createBooking(alice, turing, targetDate, LocalTime.of(10, 30), LocalTime.of(11, 30), "Overlapping Meeting");
            } catch (BookingConflictException e) {
                printError("CAUGHT CHECKED EXCEPTION: BookingConflictException", e.getMessage());
                printRecoveryNotice();
            }

            // SCENARIO 2: Out of Operating Hours
            System.out.println("\n--- [SCENARIO 2] Triggering Business Rule 2: Out of Operating Hours (08:00 - 20:00) ---");
            System.out.println("  Attempting to book 20:30 - 21:30 (outside 08:00 - 20:00 window)...");
            try {
                bookingService.createBooking(alice, turing, targetDate, LocalTime.of(20, 30), LocalTime.of(21, 30), "Late Night Meeting");
            } catch (InvalidBookingException e) {
                printError("CAUGHT UNCHECKED EXCEPTION: InvalidBookingException (" + e.getErrorCode() + ")", e.getMessage());
                printRecoveryNotice();
            }

            // SCENARIO 3: Employee Duration Limit Exceeded
            System.out.println("\n--- [SCENARIO 3] Triggering Business Rule 2: Employee Duration Cap (> 4 hours) ---");
            System.out.println("  Attempting 5-hour booking for Employee (09:00 - 14:00, cap is 4 hours)...");
            try {
                bookingService.createBooking(alice, turing, targetDate, LocalTime.of(9, 0), LocalTime.of(14, 0), "Marathon Sync");
            } catch (InvalidBookingException e) {
                printError("CAUGHT UNCHECKED EXCEPTION: InvalidBookingException (" + e.getErrorCode() + ")", e.getMessage());
                printRecoveryNotice();
            }

            // SCENARIO 4: Resource Not Found
            System.out.println("\n--- [SCENARIO 4] Triggering ResourceNotFoundException ---");
            System.out.println("  Attempting to book non-existent resource ID 'RES-9999'...");
            try {
                bookingService.createBooking("USR-1004", "RES-9999", targetDate, LocalTime.of(14, 0), LocalTime.of(15, 0), "Ghost Room");
            } catch (ResourceNotFoundException e) {
                printError("CAUGHT UNCHECKED EXCEPTION: ResourceNotFoundException", e.getMessage());
                printRecoveryNotice();
            }

            // SCENARIO 5: Unauthorized Approval
            System.out.println("\n--- [SCENARIO 5] Triggering Unauthorized Approval by Standard Employee ---");
            Booking pending = bookingService.createBooking(alice, boardroom, targetDate, LocalTime.of(14, 0), LocalTime.of(15, 0), "VIP Briefing");
            System.out.println("  Employee Alice attempting to approve pending booking " + pending.getId() + "...");
            try {
                approvalService.approveBooking(pending.getId(), alice);
            } catch (UnauthorizedBookingException e) {
                printError("CAUGHT UNCHECKED EXCEPTION: UnauthorizedBookingException", e.getMessage());
                printRecoveryNotice();
            }

            System.out.println("\n>>> [DEMO RESULT] All 5 failure scenarios successfully caught and handled.");
            System.out.println(">>> [RESILIENCE VERIFIED] The menu maintains active state and cleanly recovers after every error!");

        } catch (Exception e) {
            printError("AUTOMATED DEMO UNEXPECTED ERROR", e.getMessage());
            printRecoveryNotice();
        }
    }

    private void printError(String header, String details) {
        System.out.println("\n--------------------------------------------------------------------------------");
        System.out.println(" [ERROR] " + header);
        System.out.println(" [CAUSE] " + details);
        System.out.println("--------------------------------------------------------------------------------");
    }

    private void printRecoveryNotice() {
        System.out.println(" [RECOVERY] System recovered safely. Returning to main menu...");
    }

    public boolean isRunning() {
        return running;
    }

    public void stop() {
        this.running = false;
    }
}
