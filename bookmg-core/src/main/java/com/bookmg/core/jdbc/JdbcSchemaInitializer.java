package com.bookmg.core.jdbc;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Executes DDL statements via JDBC {@link Statement} to initialize
 * the {@code users}, {@code resources}, and {@code bookings} tables
 * in PostgreSQL (or PostgreSQL-compatible test databases).
 */
public class JdbcSchemaInitializer {
    private static final String CREATE_USERS_TABLE = """
            CREATE TABLE IF NOT EXISTS users (
                id          VARCHAR(32)  PRIMARY KEY,
                name        VARCHAR(120) NOT NULL,
                email       VARCHAR(180) NOT NULL UNIQUE,
                department  VARCHAR(80)  NOT NULL,
                role        VARCHAR(30)  NOT NULL,
                active      BOOLEAN      NOT NULL DEFAULT TRUE,
                created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
                updated_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
                CONSTRAINT chk_user_role CHECK (role IN ('ROLE_EMPLOYEE', 'ROLE_MANAGER', 'ROLE_ADMIN'))
            )
            """;

    private static final String CREATE_RESOURCES_TABLE = """
            CREATE TABLE IF NOT EXISTS resources (
                id                       VARCHAR(32)  PRIMARY KEY,
                name                     VARCHAR(150) NOT NULL,
                type                     VARCHAR(40)  NOT NULL,
                capacity                 INT          NOT NULL,
                location                 VARCHAR(150) NOT NULL,
                restricted               BOOLEAN      NOT NULL DEFAULT FALSE,
                resource_kind            VARCHAR(30)  NOT NULL DEFAULT 'RESOURCE',
                room_number              VARCHAR(40)  NULL,
                video_conference_enabled BOOLEAN      NULL,
                serial_number            VARCHAR(80)  NULL,
                portable                 BOOLEAN      NULL,
                active                   BOOLEAN      NOT NULL DEFAULT TRUE,
                created_at               TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
                updated_at               TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
                CONSTRAINT chk_resource_capacity CHECK (capacity > 0)
            )
            """;

    private static final String CREATE_BOOKINGS_TABLE = """
            CREATE TABLE IF NOT EXISTS bookings (
                id                  VARCHAR(32)  PRIMARY KEY,
                user_id             VARCHAR(32)  NOT NULL,
                resource_id         VARCHAR(32)  NOT NULL,
                booking_date        DATE         NOT NULL,
                start_time          TIME         NOT NULL,
                end_time            TIME         NOT NULL,
                status              VARCHAR(30)  NOT NULL,
                purpose             VARCHAR(255) NOT NULL,
                recurrence_group_id VARCHAR(40)  NULL,
                active              BOOLEAN      NOT NULL DEFAULT TRUE,
                created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
                updated_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
                CONSTRAINT fk_booking_user     FOREIGN KEY (user_id)     REFERENCES users(id)     ON DELETE CASCADE,
                CONSTRAINT fk_booking_resource FOREIGN KEY (resource_id) REFERENCES resources(id) ON DELETE CASCADE,
                CONSTRAINT chk_booking_time    CHECK (start_time < end_time)
            )
            """;

    private static final String CREATE_INDEX_RESOURCE_DATE =
            "CREATE INDEX IF NOT EXISTS idx_bookings_resource_date ON bookings (resource_id, booking_date, status)";
    private static final String CREATE_INDEX_USER_DATE =
            "CREATE INDEX IF NOT EXISTS idx_bookings_user_date ON bookings (user_id, booking_date)";
    private static final String CREATE_INDEX_RECURRENCE =
            "CREATE INDEX IF NOT EXISTS idx_bookings_recurrence ON bookings (recurrence_group_id)";

    private final ConnectionManager connectionManager;

    public JdbcSchemaInitializer(ConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    /**
     * Creates all required tables and indexes if they do not already exist.
     */
    public void initializeSchema() {
        try (Connection conn = connectionManager.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(CREATE_USERS_TABLE);
            stmt.execute(CREATE_RESOURCES_TABLE);
            stmt.execute(CREATE_BOOKINGS_TABLE);
            stmt.execute(CREATE_INDEX_RESOURCE_DATE);
            stmt.execute(CREATE_INDEX_USER_DATE);
            stmt.execute(CREATE_INDEX_RECURRENCE);
        } catch (SQLException e) {
            throw new DatabaseException("Failed to initialize BookMg PostgreSQL JDBC schema", e);
        }
    }
}
