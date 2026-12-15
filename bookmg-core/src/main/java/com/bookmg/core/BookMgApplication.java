package com.bookmg.core;

import com.bookmg.core.jdbc.ConnectionManager;
import com.bookmg.core.jdbc.JdbcSchemaInitializer;
import com.bookmg.core.model.Booking;
import com.bookmg.core.model.Resource;
import com.bookmg.core.model.User;
import com.bookmg.core.repository.CrudRepository;
import com.bookmg.core.repository.InMemoryRepository;
import com.bookmg.core.repository.jdbc.JdbcAnalyticsDao;
import com.bookmg.core.repository.jdbc.JdbcBookingRepository;
import com.bookmg.core.repository.jdbc.JdbcResourceRepository;
import com.bookmg.core.repository.jdbc.JdbcUserRepository;
import com.bookmg.core.service.ApprovalService;
import com.bookmg.core.service.BookingService;
import com.bookmg.core.service.CsvDataService;
import com.bookmg.core.service.ResourceService;
import com.bookmg.core.service.UserService;
import com.bookmg.core.ui.ConsoleMenu;
import com.bookmg.core.util.DataInitializer;

import java.util.Arrays;
import java.util.Scanner;

/**
 * Main application entry point for the BookMg Core Java application.
 * Bootstraps either In-Memory collections or PostgreSQL JDBC DAOs (via {@code --jdbc}
 * or {@code BOOKMG_STORAGE=postgres}), seeds enterprise data, and starts the console menu.
 */
public class BookMgApplication {

    public static void main(String[] args) {
        boolean useJdbc = Arrays.stream(args).anyMatch(a -> "--jdbc".equalsIgnoreCase(a))
                || "postgres".equalsIgnoreCase(System.getenv("BOOKMG_STORAGE"));

        CrudRepository<User, String> userRepo;
        CrudRepository<Resource, String> resourceRepo;
        CrudRepository<Booking, String> bookingRepo;
        ConnectionManager connectionManager = null;
        JdbcAnalyticsDao analyticsDao = null;

        if (useJdbc) {
            System.out.println("[BOOT] Initializing PostgreSQL JDBC persistence layer...");
            connectionManager = ConnectionManager.withDefaultConfig();
            new JdbcSchemaInitializer(connectionManager).initializeSchema();

            userRepo = new JdbcUserRepository(connectionManager);
            resourceRepo = new JdbcResourceRepository(connectionManager);
            bookingRepo = new JdbcBookingRepository(connectionManager);
            analyticsDao = new JdbcAnalyticsDao(connectionManager);

            if (userRepo.count() == 0 && resourceRepo.count() == 0) {
                DataInitializer.initialize(userRepo, resourceRepo);
                System.out.println("[BOOT] Seeded initial users and resources into PostgreSQL.");
            }
        } else {
            userRepo = new InMemoryRepository<>();
            resourceRepo = new InMemoryRepository<>();
            bookingRepo = new InMemoryRepository<>();
            DataInitializer.initialize(userRepo, resourceRepo);
        }

        // Instantiate Services
        UserService userService = new UserService(userRepo);
        ResourceService resourceService = new ResourceService(resourceRepo);
        BookingService bookingService = new BookingService(bookingRepo, resourceService, userService);
        ApprovalService approvalService = new ApprovalService(bookingRepo);

        // Launch Resilient Interactive Console Menu
        Scanner scanner = new Scanner(System.in);
        ConsoleMenu menu = new ConsoleMenu(
                bookingService, resourceService, userService, approvalService,
                new CsvDataService(), scanner, connectionManager, analyticsDao
        );
        menu.start();
    }
}
