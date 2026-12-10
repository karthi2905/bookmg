package com.bookmg.core.repository.jdbc;

import com.bookmg.core.jdbc.ConnectionManager;
import com.bookmg.core.jdbc.DatabaseException;
import com.bookmg.core.model.User;
import com.bookmg.core.repository.CrudRepository;

import java.sql.*;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Pure JDBC DAO implementation of {@link CrudRepository} for {@link User} entities.
 * Demonstrates {@link PreparedStatement}, {@link ResultSet}, batch inserts,
 * and transaction management via {@link ConnectionManager}.
 */
public class JdbcUserRepository implements CrudRepository<User, String> {

    private static final String BASE_SELECT = """
            SELECT id, name, email, department, role, active, created_at, updated_at
            FROM users
            """;

    private static final String UPDATE_SQL = """
            UPDATE users
            SET name = ?, email = ?, department = ?, role = ?, active = ?, updated_at = CURRENT_TIMESTAMP
            WHERE id = ?
            """;

    private static final String INSERT_SQL = """
            INSERT INTO users (id, name, email, department, role, active, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private final ConnectionManager connectionManager;

    public JdbcUserRepository(ConnectionManager connectionManager) {
        if (connectionManager == null) {
            throw new IllegalArgumentException("ConnectionManager cannot be null");
        }
        this.connectionManager = connectionManager;
    }

    @Override
    public User save(User entity) {
        if (entity == null) {
            throw new IllegalArgumentException("User cannot be null");
        }
        return connectionManager.executeInTransaction(conn -> {
            int updated;
            try (PreparedStatement updateStmt = conn.prepareStatement(UPDATE_SQL)) {
                updateStmt.setString(1, entity.getName());
                updateStmt.setString(2, entity.getEmail());
                updateStmt.setString(3, entity.getDepartment());
                updateStmt.setString(4, entity.getRole().name());
                updateStmt.setBoolean(5, entity.isActive());
                updateStmt.setString(6, entity.getId());
                updated = updateStmt.executeUpdate();
            }

            if (updated == 0) {
                try (PreparedStatement insertStmt = conn.prepareStatement(INSERT_SQL)) {
                    insertStmt.setString(1, entity.getId());
                    insertStmt.setString(2, entity.getName());
                    insertStmt.setString(3, entity.getEmail());
                    insertStmt.setString(4, entity.getDepartment());
                    insertStmt.setString(5, entity.getRole().name());
                    insertStmt.setBoolean(6, entity.isActive());
                    insertStmt.setTimestamp(7, Timestamp.valueOf(entity.getCreatedAt()));
                    insertStmt.setTimestamp(8, Timestamp.valueOf(
                            entity.getUpdatedAt() != null ? entity.getUpdatedAt() : entity.getCreatedAt()));
                    insertStmt.executeUpdate();
                }
            }
            return entity;
        });
    }

    /**
     * Inserts a batch of new users in a single JDBC transaction using {@link PreparedStatement#addBatch()}.
     */
    public int[] saveAllBatch(Collection<? extends User> users) {
        if (users == null || users.isEmpty()) {
            return new int[0];
        }
        return connectionManager.executeInTransaction(conn -> {
            try (PreparedStatement stmt = conn.prepareStatement(INSERT_SQL)) {
                for (User user : users) {
                    stmt.setString(1, user.getId());
                    stmt.setString(2, user.getName());
                    stmt.setString(3, user.getEmail());
                    stmt.setString(4, user.getDepartment());
                    stmt.setString(5, user.getRole().name());
                    stmt.setBoolean(6, user.isActive());
                    stmt.setTimestamp(7, Timestamp.valueOf(user.getCreatedAt()));
                    stmt.setTimestamp(8, Timestamp.valueOf(
                            user.getUpdatedAt() != null ? user.getUpdatedAt() : user.getCreatedAt()));
                    stmt.addBatch();
                }
                return stmt.executeBatch();
            }
        });
    }

    @Override
    public Optional<User> findById(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        String sql = BASE_SELECT + " WHERE id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, id.trim());
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? Optional.of(JdbcRowMappers.mapUser(rs, "")) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to find user by id: " + id, e);
        }
    }

    public Optional<User> findByEmail(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }
        String sql = BASE_SELECT + " WHERE LOWER(email) = LOWER(?)";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, email.trim());
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? Optional.of(JdbcRowMappers.mapUser(rs, "")) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to find user by email: " + email, e);
        }
    }

    public List<User> findByDepartment(String department) {
        String sql = BASE_SELECT + " WHERE UPPER(department) = UPPER(?) ORDER BY name ASC";
        List<User> results = new ArrayList<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, department != null ? department.trim() : "");
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    results.add(JdbcRowMappers.mapUser(rs, ""));
                }
            }
            return results;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to query users by department: " + department, e);
        }
    }

    @Override
    public List<User> findAll() {
        String sql = BASE_SELECT + " ORDER BY id ASC";
        List<User> users = new ArrayList<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                users.add(JdbcRowMappers.mapUser(rs, ""));
            }
            return users;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to fetch all users", e);
        }
    }

    @Override
    public boolean existsById(String id) {
        if (id == null || id.isBlank()) {
            return false;
        }
        String sql = "SELECT 1 FROM users WHERE id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, id.trim());
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to check user existence: " + id, e);
        }
    }

    @Override
    public boolean deleteById(String id) {
        if (id == null || id.isBlank()) {
            return false;
        }
        String sql = "DELETE FROM users WHERE id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, id.trim());
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to delete user: " + id, e);
        }
    }

    @Override
    public long count() {
        String sql = "SELECT COUNT(*) FROM users";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0L;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to count users", e);
        }
    }

    @Override
    public void clear() {
        try (Connection conn = connectionManager.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("DELETE FROM users");
        } catch (SQLException e) {
            throw new DatabaseException("Failed to clear users table", e);
        }
    }
}
