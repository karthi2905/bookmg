package com.bookmg.core.jdbc;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pure JDBC {@link DriverManager} connection factory and metadata inspector.
 * Demonstrates explicit JDBC driver loading, connection lifecycle management,
 * transactional execution helper, and {@link DatabaseMetaData} inspection.
 */
public class ConnectionManager {
    private final DatabaseConfig config;

    public ConnectionManager(DatabaseConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("DatabaseConfig cannot be null");
        }
        this.config = config;
        loadDriver(config.getDriverClassName());
    }

    public static ConnectionManager withDefaultConfig() {
        return new ConnectionManager(DatabaseConfig.loadDefault());
    }

    private void loadDriver(String driverClassName) {
        try {
            Class.forName(driverClassName);
        } catch (ClassNotFoundException e) {
            throw new DatabaseException("JDBC Driver class not found: " + driverClassName, e);
        }
    }

    /**
     * Opens a new JDBC {@link Connection} using {@link DriverManager}.
     * Callers must close the connection using try-with-resources.
     */
    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(config.getUrl(), config.getUser(), config.getPassword());
    }

    /**
     * Executes work inside an explicit ACID transaction with commit/rollback handling.
     */
    public <T> T executeInTransaction(SqlWork<T> work) {
        try (Connection conn = getConnection()) {
            boolean previousAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                T result = work.execute(conn);
                conn.commit();
                return result;
            } catch (Exception ex) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    ex.addSuppressed(rollbackEx);
                }
                if (ex instanceof RuntimeException runtimeEx) {
                    throw runtimeEx;
                }
                throw new DatabaseException("Transaction rolled back due to error: " + ex.getMessage(), ex);
            } finally {
                try {
                    conn.setAutoCommit(previousAutoCommit);
                } catch (SQLException ignored) {
                    // Connection is closing in try-with-resources
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to acquire/manage JDBC transaction connection", e);
        }
    }

    /**
     * Verifies database connectivity with a short timeout.
     */
    public boolean isReachable(int timeoutSeconds) {
        try (Connection conn = getConnection()) {
            return conn.isValid(timeoutSeconds);
        } catch (SQLException e) {
            return false;
        }
    }

    /**
     * Inspects live database & driver capabilities via {@link DatabaseMetaData}.
     */
    public Map<String, String> getDatabaseMetadataSummary() {
        Map<String, String> meta = new LinkedHashMap<>();
        try (Connection conn = getConnection()) {
            DatabaseMetaData dbMeta = conn.getMetaData();
            meta.put("Database Product", dbMeta.getDatabaseProductName());
            meta.put("Database Version", dbMeta.getDatabaseProductVersion());
            meta.put("JDBC Driver", dbMeta.getDriverName() + " " + dbMeta.getDriverVersion());
            meta.put("JDBC URL", dbMeta.getURL());
            meta.put("Connected User", dbMeta.getUserName());
            meta.put("Supports Transactions", String.valueOf(dbMeta.supportsTransactions()));
            meta.put("Supports Batch Updates", String.valueOf(dbMeta.supportsBatchUpdates()));
            meta.put("Supports Savepoints", String.valueOf(dbMeta.supportsSavepoints()));
        } catch (SQLException e) {
            throw new DatabaseException("Unable to inspect DatabaseMetaData", e);
        }
        return meta;
    }

    public DatabaseConfig getConfig() {
        return config;
    }

    @FunctionalInterface
    public interface SqlWork<T> {
        T execute(Connection conn) throws Exception;
    }
}
