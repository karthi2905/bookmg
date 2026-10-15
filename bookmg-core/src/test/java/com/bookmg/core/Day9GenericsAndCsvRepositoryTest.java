package com.bookmg.core;

import com.bookmg.core.exception.CsvParseException;
import com.bookmg.core.model.*;
import com.bookmg.core.repository.CrudRepository;
import com.bookmg.core.repository.InMemoryRepository;
import com.bookmg.core.service.CsvDataService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Day 9 — CrudRepository<T, ID>, Generic Reuse & CSV Seed Data Loading (Try-with-Resources)")
class Day9GenericsAndCsvRepositoryTest {

    private CrudRepository<User, String> userRepo;
    private CrudRepository<Resource, String> resourceRepo;
    private CrudRepository<Booking, String> bookingRepo;
    private CsvDataService csvDataService;

    @BeforeEach
    void setup() {
        userRepo = new InMemoryRepository<>();
        resourceRepo = new InMemoryRepository<>();
        bookingRepo = new InMemoryRepository<>();
        csvDataService = new CsvDataService();
    }

    // =========================================================================
    // Generic CrudRepository<T, ID> Reuse Across All Entities (Day 9)
    // =========================================================================

    @Test
    @DisplayName("Day 9: CrudRepository is reused for User, Resource, and Booking entities")
    void testCrudRepositoryPolymorphicReuse() {
        // 1. Test User repo
        Employee user = new Employee("USR-9001", "Grace Hopper", "grace@bookmg.com", "RESEARCH");
        userRepo.save(user);
        assertEquals(1, userRepo.count());
        assertTrue(userRepo.existsById("USR-9001"));
        assertEquals("Grace Hopper", userRepo.findById("USR-9001").orElseThrow().getName());

        // 2. Test Resource repo
        MeetingRoom room = new MeetingRoom("RES-9001", "Ada Lab", ResourceType.MEETING_ROOM, 16, "Tower A", false, "101", true);
        resourceRepo.save(room);
        assertEquals(1, resourceRepo.count());
        assertTrue(resourceRepo.existsById("RES-9001"));

        // 3. Test Booking repo
        Booking booking = new Booking("BKG-9001", user, room, LocalDate.now().plusDays(1),
                LocalTime.of(10, 0), LocalTime.of(11, 0), BookingStatus.CONFIRMED, "Research Sync", null);
        bookingRepo.save(booking);
        assertEquals(1, bookingRepo.count());
        assertTrue(bookingRepo.existsById("BKG-9001"));

        // 4. Test delete and count
        boolean deleted = bookingRepo.deleteById("BKG-9001");
        assertTrue(deleted);
        assertEquals(0, bookingRepo.count());
    }

    // =========================================================================
    // CSV Seed Data Loading with Try-with-Resources (Day 9)
    // =========================================================================

    @Test
    @DisplayName("Day 9: Reads users from CSV file using try-with-resources")
    void testLoadUsersFromCsv() throws IOException, CsvParseException {
        Path csvPath = Paths.get("data", "users.csv");
        if (!csvPath.toFile().exists()) {
            csvPath = Paths.get("bookmg-core", "data", "users.csv");
        }

        List<User> users = csvDataService.loadUsersFromCsv(csvPath);
        assertNotNull(users);
        assertTrue(users.size() >= 8, "Expected at least 8 users from seed CSV");

        // Verify parsed attributes
        User admin = users.stream().filter(u -> u.getId().equals("USR-1001")).findFirst().orElseThrow();
        assertEquals("Charlie Admin", admin.getName());
        assertEquals("admin@bookmg.com", admin.getEmail());
        assertEquals(Role.ROLE_ADMIN, admin.getRole());
        assertEquals("IT", admin.getDepartment());
    }

    @Test
    @DisplayName("Day 9: Reads resources from CSV file using try-with-resources")
    void testLoadResourcesFromCsv() throws IOException, CsvParseException {
        Path csvPath = Paths.get("data", "resources.csv");
        if (!csvPath.toFile().exists()) {
            csvPath = Paths.get("bookmg-core", "data", "resources.csv");
        }

        List<Resource> resources = csvDataService.loadResourcesFromCsv(csvPath);
        assertNotNull(resources);
        assertTrue(resources.size() >= 8, "Expected at least 8 resources from seed CSV");

        // Verify parsed meeting room
        Resource turing = resources.stream().filter(r -> r.getId().equals("RES-1001")).findFirst().orElseThrow();
        assertEquals("Turing Room", turing.getName());
        assertEquals(ResourceType.MEETING_ROOM, turing.getType());
        assertEquals(12, turing.getCapacity());
        assertFalse(turing.isRestricted());
        assertInstanceOf(MeetingRoom.class, turing);
    }

    @Test
    @DisplayName("Day 9: Seeds repositories directly from CSV files")
    void testSeedRepositoriesFromCsv() throws IOException, CsvParseException {
        Path usersCsv = Paths.get("data", "users.csv");
        Path resCsv = Paths.get("data", "resources.csv");
        if (!usersCsv.toFile().exists()) {
            usersCsv = Paths.get("bookmg-core", "data", "users.csv");
            resCsv = Paths.get("bookmg-core", "data", "resources.csv");
        }

        int totalSeeded = csvDataService.seedRepositoriesFromCsv(usersCsv, resCsv, userRepo, resourceRepo);
        assertTrue(totalSeeded >= 16);
        assertEquals(totalSeeded, userRepo.count() + resourceRepo.count());
    }

    @Test
    @DisplayName("Day 9: Malformed CSV line throws CsvParseException with 1-based line number")
    void testMalformedCsvLineNumberError(@TempDir Path tempDir) throws IOException {
        Path badCsv = tempDir.resolve("bad_users.csv");
        String content = """
                id,name,email,department,role
                USR-1001,Valid User,valid@test.com,IT,ADMIN
                USR-1002,MissingColumns
                USR-1003,Another User,another@test.com,HR,EMPLOYEE
                """;
        Files.writeString(badCsv, content);

        CsvParseException ex = assertThrows(CsvParseException.class, () ->
                csvDataService.loadUsersFromCsv(badCsv));

        assertEquals(3, ex.getLineNumber(), "Line 3 contains insufficient columns");
        assertTrue(ex.getMessage().contains("Insufficient columns"));
    }

    @Test
    @DisplayName("Day 9: Non-existent CSV file throws IOException")
    void testMissingCsvThrowsIOException() {
        Path nonExistent = Paths.get("data", "ghost_file.csv");
        assertThrows(IOException.class, () ->
                csvDataService.loadUsersFromCsv(nonExistent));
    }
}
