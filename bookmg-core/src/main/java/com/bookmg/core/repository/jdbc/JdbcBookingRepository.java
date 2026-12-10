package com.bookmg.core.repository.jdbc;

import com.bookmg.core.jdbc.ConnectionManager;
import com.bookmg.core.jdbc.DatabaseException;
import com.bookmg.core.model.Booking;
import com.bookmg.core.model.BookingStatus;
import com.bookmg.core.repository.CrudRepository;

import java.sql.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Pure JDBC DAO implementation of {@link CrudRepository} for {@link Booking} entities.
 * Uses multi-table {@code INNER JOIN} queries, parameterized interval conflict detection,
 * and explicit ACID transactions with {@link Savepoint} support for recurring series.
 */
public class JdbcBookingRepository implements CrudRepository<Booking, String> {

    private static final String JOIN_SELECT = """
            SELECT b.id AS b_id, b.booking_date AS b_booking_date, b.start_time AS b_start_time,
                   b.end_time AS b_end_time, b.status AS b_status, b.purpose AS b_purpose,
                   b.recurrence_group_id AS b_recurrence_group_id, b.active AS b_active,
                   b.created_at AS b_created_at, b.updated_at AS b_updated_at,
                   u.id AS u_id, u.name AS u_name, u.email AS u_email, u.department AS u_department,
                   u.role AS u_role, u.active AS u_active, u.created_at AS u_created_at, u.updated_at AS u_updated_at,
                   r.id AS r_id, r.name AS r_name, r.type AS r_type, r.capacity AS r_capacity,
                   r.location AS r_location, r.restricted AS r_restricted, r.resource_kind AS r_resource_kind,
                   r.room_number AS r_room_number, r.video_conference_enabled AS r_video_conference_enabled,
                   r.serial_number AS r_serial_number, r.portable AS r_portable, r.active AS r_active,
                   r.created_at AS r_created_at, r.updated_at AS r_updated_at
            FROM bookings b
            INNER JOIN users u ON b.user_id = u.id
            INNER JOIN resources r ON b.resource_id = r.id
            """;

    private static final String UPDATE_SQL = """
            UPDATE bookings
            SET user_id = ?, resource_id = ?, booking_date = ?, start_time = ?, end_time = ?,
                status = ?, purpose = ?, recurrence_group_id = ?, active = ?, updated_at = CURRENT_TIMESTAMP
            WHERE id = ?
            """;

    private static final String INSERT_SQL = """
            INSERT INTO bookings (
                id, user_id, resource_id, booking_date, start_time, end_time,
                status, purpose, recurrence_group_id, active, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private final ConnectionManager connectionManager;

    public JdbcBookingRepository(ConnectionManager connectionManager) {
        if (connectionManager == null) {
            throw new IllegalArgumentException("ConnectionManager cannot be null");
        }
        this.connectionManager = connectionManager;
    }

    @Override
    public Booking save(Booking entity) {
        if (entity == null) {
            throw new IllegalArgumentException("Booking cannot be null");
        }
        return connectionManager.executeInTransaction(conn -> {
            upsertBooking(conn, entity);
            return entity;
        });
    }

    /**
     * Persists a recurring booking series atomically inside a single transaction,
     * demonstrating {@link Savepoint} and {@link PreparedStatement#addBatch()}.
     */
    public List<Booking> saveSeriesAtomically(List<Booking> series) {
        if (series == null || series.isEmpty()) {
            return List.of();
        }
        return connectionManager.executeInTransaction(conn -> {
            Savepoint beforeBatch = conn.setSavepoint("before_recurring_batch");
            try (PreparedStatement stmt = conn.prepareStatement(INSERT_SQL)) {
                for (Booking b : series) {
                    bindInsertStatement(stmt, b);
                    stmt.addBatch();
                }
                stmt.executeBatch();
                return series;
            } catch (SQLException ex) {
                conn.rollback(beforeBatch);
                throw new DatabaseException("Recurring booking batch rolled back at savepoint", ex);
            }
        });
    }

    private void upsertBooking(Connection conn, Booking entity) throws SQLException {
        int updated;
        try (PreparedStatement updateStmt = conn.prepareStatement(UPDATE_SQL)) {
            updateStmt.setString(1, entity.getUser().getId());
            updateStmt.setString(2, entity.getResource().getId());
            updateStmt.setDate(3, Date.valueOf(entity.getDate()));
            updateStmt.setTime(4, Time.valueOf(entity.getStartTime()));
            updateStmt.setTime(5, Time.valueOf(entity.getEndTime()));
            updateStmt.setString(6, entity.getStatus().name());
            updateStmt.setString(7, entity.getPurpose());
            if (entity.getRecurrenceGroupId() != null) {
                updateStmt.setString(8, entity.getRecurrenceGroupId());
            } else {
                updateStmt.setNull(8, Types.VARCHAR);
            }
            updateStmt.setBoolean(9, entity.isActive());
            updateStmt.setString(10, entity.getId());
            updated = updateStmt.executeUpdate();
        }

        if (updated == 0) {
            try (PreparedStatement insertStmt = conn.prepareStatement(INSERT_SQL)) {
                bindInsertStatement(insertStmt, entity);
                insertStmt.executeUpdate();
            }
        }
    }

    private void bindInsertStatement(PreparedStatement stmt, Booking entity) throws SQLException {
        stmt.setString(1, entity.getId());
        stmt.setString(2, entity.getUser().getId());
        stmt.setString(3, entity.getResource().getId());
        stmt.setDate(4, Date.valueOf(entity.getDate()));
        stmt.setTime(5, Time.valueOf(entity.getStartTime()));
        stmt.setTime(6, Time.valueOf(entity.getEndTime()));
        stmt.setString(7, entity.getStatus().name());
        stmt.setString(8, entity.getPurpose());
        if (entity.getRecurrenceGroupId() != null) {
            stmt.setString(9, entity.getRecurrenceGroupId());
        } else {
            stmt.setNull(9, Types.VARCHAR);
        }
        stmt.setBoolean(10, entity.isActive());
        stmt.setTimestamp(11, Timestamp.valueOf(entity.getCreatedAt()));
        stmt.setTimestamp(12, Timestamp.valueOf(
                entity.getUpdatedAt() != null ? entity.getUpdatedAt() : entity.getCreatedAt()));
    }

    @Override
    public Optional<Booking> findById(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        String sql = JOIN_SELECT + " WHERE b.id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, id.trim());
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? Optional.of(JdbcRowMappers.mapJoinedBooking(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to find booking by id: " + id, e);
        }
    }

    @Override
    public List<Booking> findAll() {
        String sql = JOIN_SELECT + " ORDER BY b.booking_date ASC, b.start_time ASC, b.id ASC";
        return queryJoinedBookings(sql, stmt -> {});
    }

    /**
     * SQL interval overlap conflict query: {@code start_time < requestedEnd AND end_time > requestedStart}.
     */
    public List<Booking> findConflictingBookings(String resourceId, LocalDate date,
                                                 LocalTime startTime, LocalTime endTime) {
        String sql = JOIN_SELECT + """
                 WHERE b.resource_id = ?
                   AND b.booking_date = ?
                   AND b.status IN ('CONFIRMED', 'PENDING_APPROVAL')
                   AND b.start_time < ?
                   AND b.end_time > ?
                 ORDER BY b.start_time ASC
                """;
        return queryJoinedBookings(sql, stmt -> {
            stmt.setString(1, resourceId.trim());
            stmt.setDate(2, Date.valueOf(date));
            stmt.setTime(3, Time.valueOf(endTime));
            stmt.setTime(4, Time.valueOf(startTime));
        });
    }

    public List<Booking> findByUserId(String userId) {
        String sql = JOIN_SELECT + " WHERE b.user_id = ? ORDER BY b.booking_date ASC, b.start_time ASC";
        return queryJoinedBookings(sql, stmt -> stmt.setString(1, userId.trim()));
    }

    public List<Booking> findByResourceAndDate(String resourceId, LocalDate date) {
        String sql = JOIN_SELECT + " WHERE b.resource_id = ? AND b.booking_date = ? ORDER BY b.start_time ASC";
        return queryJoinedBookings(sql, stmt -> {
            stmt.setString(1, resourceId.trim());
            stmt.setDate(2, Date.valueOf(date));
        });
    }

    public List<Booking> findByStatus(BookingStatus status) {
        String sql = JOIN_SELECT + " WHERE b.status = ? ORDER BY b.booking_date ASC, b.start_time ASC";
        return queryJoinedBookings(sql, stmt -> stmt.setString(1, status.name()));
    }

    /**
     * Bulk SQL {@code UPDATE} cancelling all active bookings in a recurring series.
     */
    public int cancelSeriesByGroupId(String recurrenceGroupId) {
        String sql = """
                UPDATE bookings
                SET status = 'CANCELLED', active = FALSE, updated_at = CURRENT_TIMESTAMP
                WHERE UPPER(recurrence_group_id) = UPPER(?)
                  AND status IN ('CONFIRMED', 'PENDING_APPROVAL')
                """;
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, recurrenceGroupId.trim());
            return stmt.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Failed to cancel series in database: " + recurrenceGroupId, e);
        }
    }

    @Override
    public boolean existsById(String id) {
        if (id == null || id.isBlank()) {
            return false;
        }
        String sql = "SELECT 1 FROM bookings WHERE id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, id.trim());
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to check booking existence: " + id, e);
        }
    }

    @Override
    public boolean deleteById(String id) {
        if (id == null || id.isBlank()) {
            return false;
        }
        String sql = "DELETE FROM bookings WHERE id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, id.trim());
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to delete booking: " + id, e);
        }
    }

    @Override
    public long count() {
        String sql = "SELECT COUNT(*) FROM bookings";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0L;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to count bookings", e);
        }
    }

    @Override
    public void clear() {
        try (Connection conn = connectionManager.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("DELETE FROM bookings");
        } catch (SQLException e) {
            throw new DatabaseException("Failed to clear bookings table", e);
        }
    }

    private List<Booking> queryJoinedBookings(String sql, StatementBinder binder) {
        List<Booking> bookings = new ArrayList<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            binder.bind(stmt);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    bookings.add(JdbcRowMappers.mapJoinedBooking(rs));
                }
            }
            return bookings;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to execute booking JOIN query", e);
        }
    }

    @FunctionalInterface
    private interface StatementBinder {
        void bind(PreparedStatement stmt) throws SQLException;
    }
}
