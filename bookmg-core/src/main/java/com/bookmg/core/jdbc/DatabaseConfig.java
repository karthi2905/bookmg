package com.bookmg.core.jdbc;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Immutable JDBC configuration loaded from {@code db.properties} and
 * overridable via environment variables ({@code BOOKMG_DB_URL},
 * {@code BOOKMG_DB_USER}, {@code BOOKMG_DB_PASSWORD}) or JVM system properties.
 */
public final class DatabaseConfig {
    private static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/bookmg_core?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&createDatabaseIfNotExist=true";
    private static final String DEFAULT_USER = "root";
    private static final String DEFAULT_PASSWORD = "root";
    private static final String DEFAULT_DRIVER = "com.mysql.cj.jdbc.Driver";

    private final String url;
    private final String user;
    private final String password;
    private final String driverClassName;

    public DatabaseConfig(String url, String user, String password, String driverClassName) {
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException("JDBC URL cannot be blank");
        }
        this.url = url.trim();
        this.user = (user != null) ? user : "";
        this.password = (password != null) ? password : "";
        this.driverClassName = (driverClassName != null && !driverClassName.isBlank())
                ? driverClassName.trim()
                : DEFAULT_DRIVER;
    }

    /**
     * Resolves configuration using precedence:
     * System Property -> Environment Variable -> db.properties -> MySQL defaults.
     */
    public static DatabaseConfig loadDefault() {
        Properties props = new Properties();
        try (InputStream in = DatabaseConfig.class.getClassLoader().getResourceAsStream("db.properties")) {
            if (in != null) {
                props.load(in);
            }
        } catch (IOException e) {
            throw new DatabaseException("Failed to load db.properties from classpath", e);
        }

        String url = firstNonBlank(
                System.getProperty("bookmg.db.url"),
                System.getenv("BOOKMG_DB_URL"),
                props.getProperty("db.url"),
                DEFAULT_URL
        );
        String user = firstNonBlank(
                System.getProperty("bookmg.db.user"),
                System.getenv("BOOKMG_DB_USER"),
                props.getProperty("db.user"),
                DEFAULT_USER
        );
        String password = firstNonEmpty(
                System.getProperty("bookmg.db.password"),
                System.getenv("BOOKMG_DB_PASSWORD"),
                props.getProperty("db.password"),
                DEFAULT_PASSWORD
        );
        String driver = firstNonBlank(
                System.getProperty("bookmg.db.driver"),
                System.getenv("BOOKMG_DB_DRIVER"),
                props.getProperty("db.driver"),
                DEFAULT_DRIVER
        );

        return new DatabaseConfig(url, user, password, driver);
    }

    private static String firstNonBlank(String... candidates) {
        for (String c : candidates) {
            if (c != null && !c.isBlank()) {
                return c.trim();
            }
        }
        return "";
    }

    private static String firstNonEmpty(String... candidates) {
        for (String c : candidates) {
            if (c != null) {
                return c;
            }
        }
        return "";
    }

    public String getUrl() {
        return url;
    }

    public String getUser() {
        return user;
    }

    public String getPassword() {
        return password;
    }

    public String getDriverClassName() {
        return driverClassName;
    }
}
