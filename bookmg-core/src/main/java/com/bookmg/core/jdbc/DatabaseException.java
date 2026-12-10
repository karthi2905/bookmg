package com.bookmg.core.jdbc;

import java.sql.SQLException;

/**
 * Unchecked exception wrapping JDBC {@link SQLException} details
 * (SQLState and vendor error code) without leaking low-level SQL plumbing
 * into upper service signatures.
 */
public class DatabaseException extends RuntimeException {
    private final String sqlState;
    private final int errorCode;

    public DatabaseException(String message, Throwable cause) {
        super(message, cause);
        if (cause instanceof SQLException sqlEx) {
            this.sqlState = sqlEx.getSQLState();
            this.errorCode = sqlEx.getErrorCode();
        } else {
            this.sqlState = null;
            this.errorCode = -1;
        }
    }

    public DatabaseException(String message) {
        super(message);
        this.sqlState = null;
        this.errorCode = -1;
    }

    public String getSqlState() {
        return sqlState;
    }

    public int getErrorCode() {
        return errorCode;
    }
}
