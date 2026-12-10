package com.bookmg.core.repository.jdbc;

import com.bookmg.core.jdbc.ConnectionManager;
import com.bookmg.core.jdbc.DatabaseException;
import com.bookmg.core.model.Equipment;
import com.bookmg.core.model.MeetingRoom;
import com.bookmg.core.model.Resource;
import com.bookmg.core.model.ResourceType;
import com.bookmg.core.repository.CrudRepository;

import java.sql.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

/**
 * Pure JDBC DAO implementation of {@link CrudRepository} for {@link Resource} hierarchy
 * ({@link Resource}, {@link MeetingRoom}, {@link Equipment}) using single-table inheritance.
 */
public class JdbcResourceRepository implements CrudRepository<Resource, String> {

    private static final String BASE_SELECT = """
            SELECT id, name, type, capacity, location, restricted,
                   resource_kind, room_number, video_conference_enabled,
                   serial_number, portable, active, created_at, updated_at
            FROM resources
            """;

    private static final String UPDATE_SQL = """
            UPDATE resources
            SET name = ?, type = ?, capacity = ?, location = ?, restricted = ?,
                resource_kind = ?, room_number = ?, video_conference_enabled = ?,
                serial_number = ?, portable = ?, active = ?, updated_at = CURRENT_TIMESTAMP
            WHERE id = ?
            """;

    private static final String INSERT_SQL = """
            INSERT INTO resources (
                id, name, type, capacity, location, restricted,
                resource_kind, room_number, video_conference_enabled,
                serial_number, portable, active, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private final ConnectionManager connectionManager;

    public JdbcResourceRepository(ConnectionManager connectionManager) {
        if (connectionManager == null) {
            throw new IllegalArgumentException("ConnectionManager cannot be null");
        }
        this.connectionManager = connectionManager;
    }

    @Override
    public Resource save(Resource entity) {
        if (entity == null) {
            throw new IllegalArgumentException("Resource cannot be null");
        }
        return connectionManager.executeInTransaction(conn -> {
            String kind = resolveKind(entity);
            int updated;
            try (PreparedStatement updateStmt = conn.prepareStatement(UPDATE_SQL)) {
                bindCommonFields(updateStmt, entity, kind, 1);
                updateStmt.setString(12, entity.getId());
                updated = updateStmt.executeUpdate();
            }

            if (updated == 0) {
                try (PreparedStatement insertStmt = conn.prepareStatement(INSERT_SQL)) {
                    insertStmt.setString(1, entity.getId());
                    bindCommonFields(insertStmt, entity, kind, 2);
                    insertStmt.setTimestamp(13, Timestamp.valueOf(entity.getCreatedAt()));
                    insertStmt.setTimestamp(14, Timestamp.valueOf(
                            entity.getUpdatedAt() != null ? entity.getUpdatedAt() : entity.getCreatedAt()));
                    insertStmt.executeUpdate();
                }
            }
            return entity;
        });
    }

    private void bindCommonFields(PreparedStatement stmt, Resource entity, String kind, int startIdx)
            throws SQLException {
        stmt.setString(startIdx, entity.getName());
        stmt.setString(startIdx + 1, entity.getType().name());
        stmt.setInt(startIdx + 2, entity.getCapacity());
        stmt.setString(startIdx + 3, entity.getLocation());
        stmt.setBoolean(startIdx + 4, entity.isRestricted());
        stmt.setString(startIdx + 5, kind);

        if (entity instanceof MeetingRoom room) {
            stmt.setString(startIdx + 6, room.getRoomNumber());
            stmt.setBoolean(startIdx + 7, room.isVideoConferenceEnabled());
            stmt.setNull(startIdx + 8, Types.VARCHAR);
            stmt.setNull(startIdx + 9, Types.BOOLEAN);
        } else if (entity instanceof Equipment equipment) {
            stmt.setNull(startIdx + 6, Types.VARCHAR);
            stmt.setNull(startIdx + 7, Types.BOOLEAN);
            stmt.setString(startIdx + 8, equipment.getSerialNumber());
            stmt.setBoolean(startIdx + 9, equipment.isPortable());
        } else {
            stmt.setNull(startIdx + 6, Types.VARCHAR);
            stmt.setNull(startIdx + 7, Types.BOOLEAN);
            stmt.setNull(startIdx + 8, Types.VARCHAR);
            stmt.setNull(startIdx + 9, Types.BOOLEAN);
        }
        stmt.setBoolean(startIdx + 10, entity.isActive());
    }

    private String resolveKind(Resource entity) {
        if (entity instanceof MeetingRoom) return "MEETING_ROOM";
        if (entity instanceof Equipment) return "EQUIPMENT";
        return "RESOURCE";
    }

    @Override
    public Optional<Resource> findById(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        String sql = BASE_SELECT + " WHERE id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, id.trim());
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? Optional.of(JdbcRowMappers.mapResource(rs, "")) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to find resource by id: " + id, e);
        }
    }

    @Override
    public List<Resource> findAll() {
        String sql = BASE_SELECT + " ORDER BY id ASC";
        List<Resource> resources = new ArrayList<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                resources.add(JdbcRowMappers.mapResource(rs, ""));
            }
            return resources;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to fetch all resources", e);
        }
    }

    /**
     * Dynamic parameterized SQL search supporting optional multi-criteria filters.
     */
    public List<Resource> searchResources(ResourceType type, Integer minCapacity,
                                          String keyword, Boolean restrictedOnly) {
        StringBuilder sql = new StringBuilder(BASE_SELECT).append(" WHERE active = TRUE");
        List<Object> params = new ArrayList<>();

        if (type != null) {
            sql.append(" AND type = ?");
            params.add(type.name());
        }
        if (minCapacity != null) {
            sql.append(" AND capacity >= ?");
            params.add(minCapacity);
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(location) LIKE ? OR LOWER(name) LIKE ?)");
            String likePattern = "%" + keyword.trim().toLowerCase() + "%";
            params.add(likePattern);
            params.add(likePattern);
        }
        if (restrictedOnly != null) {
            sql.append(" AND restricted = ?");
            params.add(restrictedOnly);
        }
        sql.append(" ORDER BY capacity ASC, name ASC");

        List<Resource> results = new ArrayList<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                stmt.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    results.add(JdbcRowMappers.mapResource(rs, ""));
                }
            }
            return results;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to execute dynamic resource search", e);
        }
    }

    /**
     * SQL anti-join ({@code NOT EXISTS}) finding resources free for a requested date & time slot.
     */
    public List<Resource> findAvailableResources(LocalDate date, LocalTime startTime, LocalTime endTime,
                                                 Integer minCapacity) {
        String sql = """
                SELECT r.id, r.name, r.type, r.capacity, r.location, r.restricted,
                       r.resource_kind, r.room_number, r.video_conference_enabled,
                       r.serial_number, r.portable, r.active, r.created_at, r.updated_at
                FROM resources r
                WHERE r.active = TRUE
                  AND r.capacity >= ?
                  AND NOT EXISTS (
                      SELECT 1
                      FROM bookings b
                      WHERE b.resource_id = r.id
                        AND b.booking_date = ?
                        AND b.status IN ('CONFIRMED', 'PENDING_APPROVAL')
                        AND b.start_time < ?
                        AND b.end_time   > ?
                  )
                ORDER BY r.capacity ASC, r.name ASC
                """;
        List<Resource> results = new ArrayList<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, minCapacity != null ? minCapacity : 1);
            stmt.setDate(2, java.sql.Date.valueOf(date));
            stmt.setTime(3, Time.valueOf(endTime));
            stmt.setTime(4, Time.valueOf(startTime));
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    results.add(JdbcRowMappers.mapResource(rs, ""));
                }
            }
            return results;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to query available resources", e);
        }
    }

    public Set<String> findUniqueLocations() {
        String sql = "SELECT DISTINCT location FROM resources WHERE active = TRUE ORDER BY location ASC";
        Set<String> locations = new LinkedHashSet<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                locations.add(rs.getString("location"));
            }
            return locations;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to fetch distinct locations", e);
        }
    }

    @Override
    public boolean existsById(String id) {
        if (id == null || id.isBlank()) {
            return false;
        }
        String sql = "SELECT 1 FROM resources WHERE id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, id.trim());
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to check resource existence: " + id, e);
        }
    }

    @Override
    public boolean deleteById(String id) {
        if (id == null || id.isBlank()) {
            return false;
        }
        String sql = "DELETE FROM resources WHERE id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, id.trim());
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to delete resource: " + id, e);
        }
    }

    @Override
    public long count() {
        String sql = "SELECT COUNT(*) FROM resources";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0L;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to count resources", e);
        }
    }

    @Override
    public void clear() {
        try (Connection conn = connectionManager.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("DELETE FROM resources");
        } catch (SQLException e) {
            throw new DatabaseException("Failed to clear resources table", e);
        }
    }
}
