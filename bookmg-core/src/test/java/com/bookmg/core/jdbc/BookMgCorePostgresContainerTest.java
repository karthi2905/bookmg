package com.bookmg.core.jdbc;

import com.bookmg.core.exception.BookingConflictException;
import com.bookmg.core.model.Booking;
import com.bookmg.core.repository.jdbc.JdbcAnalyticsDao;
import com.bookmg.core.repository.jdbc.JdbcBookingRepository;
import com.bookmg.core.repository.jdbc.JdbcResourceRepository;
import com.bookmg.core.repository.jdbc.JdbcUserRepository;
import com.bookmg.core.service.BookingService;
import com.bookmg.core.service.ResourceService;
import com.bookmg.core.service.UserService;
import com.bookmg.core.util.DataInitializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
@DisplayName("bookmg-core Real PostgreSQL Testcontainers Integration Test")
class BookMgCorePostgresContainerTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("bookmg_core")
            .withUsername("postgres")
            .withPassword("postgres");

    @Test
    @DisplayName("Pure JDBC DAOs and SQL analytics execute against real PostgreSQL container")
    void testJdbcDaosAgainstPostgresContainer() throws BookingConflictException {
        DatabaseConfig config = new DatabaseConfig(
                postgres.getJdbcUrl(),
                postgres.getUsername(),
                postgres.getPassword(),
                "org.postgresql.Driver"
        );
        ConnectionManager cm = new ConnectionManager(config);
        new JdbcSchemaInitializer(cm).initializeSchema();

        JdbcUserRepository userRepo = new JdbcUserRepository(cm);
        JdbcResourceRepository resourceRepo = new JdbcResourceRepository(cm);
        JdbcBookingRepository bookingRepo = new JdbcBookingRepository(cm);
        JdbcAnalyticsDao analyticsDao = new JdbcAnalyticsDao(cm);

        DataInitializer.initialize(userRepo, resourceRepo);

        BookingService bookingService = new BookingService(
                bookingRepo, new ResourceService(resourceRepo), new UserService(userRepo)
        );
        Booking b = bookingService.createBooking(
                "USR-1004", "RES-1001", LocalDate.now().plusDays(4),
                LocalTime.of(10, 0), LocalTime.of(11, 30), "Postgres Container Test"
        );
        assertNotNull(b.getId());

        List<JdbcAnalyticsDao.DepartmentReportRow> report = analyticsDao.getDepartmentUtilizationReport();
        assertEquals(1, report.size());
        assertEquals("ENGINEERING", report.get(0).department());
        assertEquals(1.5, report.get(0).totalHoursBooked(), 0.01);
    }
}
