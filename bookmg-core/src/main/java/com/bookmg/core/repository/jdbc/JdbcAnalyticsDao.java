package com.bookmg.core.repository.jdbc;

import com.bookmg.core.jdbc.ConnectionManager;
import com.bookmg.core.jdbc.DatabaseException;

import java.sql.*;
import java.util.*;

/**
 * Analytical & metadata DAO showcasing PostgreSQL aggregate queries
 * ({@code GROUP BY}, {@code HAVING}, {@code LEFT JOIN}, {@code COALESCE}, {@code EXTRACT(EPOCH FROM ...)})
 * and {@link ResultSetMetaData} dynamic column inspection.
 */
public class JdbcAnalyticsDao {

    public record DepartmentReportRow(
            String department,
            long totalBookings,
            long confirmedCount,
            long pendingCount,
            double totalHoursBooked
    ) {}

    public record ResourceUtilizationRow(
            String resourceId,
            String resourceName,
            String resourceType,
            long bookingCount,
            double totalHoursBooked
    ) {}

    private final ConnectionManager connectionManager;

    public JdbcAnalyticsDao(ConnectionManager connectionManager) {
        if (connectionManager == null) {
            throw new IllegalArgumentException("ConnectionManager cannot be null");
        }
        this.connectionManager = connectionManager;
    }

    /**
     * Aggregates active bookings by user department using {@code INNER JOIN}, {@code GROUP BY},
     * conditional {@code SUM(CASE WHEN ...)}, and {@code EXTRACT(EPOCH FROM ...)}.
     */
    public List<DepartmentReportRow> getDepartmentUtilizationReport() {
        String sql = """
                SELECT u.department,
                       COUNT(b.id) AS total_bookings,
                       SUM(CASE WHEN b.status = 'CONFIRMED' THEN 1 ELSE 0 END) AS confirmed_count,
                       SUM(CASE WHEN b.status = 'PENDING_APPROVAL' THEN 1 ELSE 0 END) AS pending_count,
                       ROUND(CAST(SUM(EXTRACT(EPOCH FROM (b.end_time - b.start_time)) / 3600.0) AS NUMERIC), 2) AS total_hours
                FROM bookings b
                INNER JOIN users u ON b.user_id = u.id
                WHERE b.status IN ('CONFIRMED', 'PENDING_APPROVAL')
                GROUP BY u.department
                HAVING COUNT(b.id) >= 1
                ORDER BY total_hours DESC, u.department ASC
                """;
        List<DepartmentReportRow> rows = new ArrayList<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                rows.add(new DepartmentReportRow(
                        rs.getString("department"),
                        rs.getLong("total_bookings"),
                        rs.getLong("confirmed_count"),
                        rs.getLong("pending_count"),
                        rs.getDouble("total_hours")
                ));
            }
            return rows;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to generate department utilization SQL report", e);
        }
    }

    /**
     * Ranks all resources (including unused ones with 0 bookings) via {@code LEFT JOIN} + {@code COALESCE}.
     */
    public List<ResourceUtilizationRow> getResourceUtilizationRanking() {
        String sql = """
                SELECT r.id,
                       r.name,
                       r.type,
                       COUNT(b.id) AS booking_count,
                       COALESCE(ROUND(CAST(SUM(EXTRACT(EPOCH FROM (b.end_time - b.start_time)) / 3600.0) AS NUMERIC), 2), 0.00) AS total_hours
                FROM resources r
                LEFT JOIN bookings b
                       ON b.resource_id = r.id
                      AND b.status IN ('CONFIRMED', 'PENDING_APPROVAL')
                GROUP BY r.id, r.name, r.type
                ORDER BY total_hours DESC, r.name ASC
                """;
        List<ResourceUtilizationRow> rows = new ArrayList<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                rows.add(new ResourceUtilizationRow(
                        rs.getString("id"),
                        rs.getString("name"),
                        rs.getString("type"),
                        rs.getLong("booking_count"),
                        rs.getDouble("total_hours")
                ));
            }
            return rows;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to generate resource utilization SQL ranking", e);
        }
    }

    /**
     * Executes a read-only {@code SELECT} query and uses {@link ResultSetMetaData}
     * to dynamically extract column labels and row values.
     */
    public List<Map<String, Object>> executeDynamicSelect(String selectSql) {
        if (selectSql == null || !selectSql.trim().toUpperCase(Locale.ROOT).startsWith("SELECT")) {
            throw new IllegalArgumentException("Only SELECT queries are permitted in executeDynamicSelect");
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection conn = connectionManager.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(selectSql)) {
            ResultSetMetaData meta = rs.getMetaData();
            int colCount = meta.getColumnCount();
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= colCount; i++) {
                    row.put(meta.getColumnLabel(i), rs.getObject(i));
                }
                rows.add(row);
            }
            return rows;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to execute dynamic SELECT query", e);
        }
    }
}
