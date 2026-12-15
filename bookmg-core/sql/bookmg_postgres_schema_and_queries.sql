-- =============================================================================
-- BookMg Core — PostgreSQL Database Schema & Reference JDBC Queries
-- =============================================================================
-- Run step 1 against the 'postgres' database to create bookmg_core,
-- then connect to 'bookmg_core' (or let JdbcSchemaInitializer create tables).

-- CREATE DATABASE bookmg_core;
-- \c bookmg_core;

-- -----------------------------------------------------------------------------
-- 1. DDL: Tables, Constraints & Indexes
-- -----------------------------------------------------------------------------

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
);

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
);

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
);

CREATE INDEX IF NOT EXISTS idx_bookings_resource_date ON bookings (resource_id, booking_date, status);
CREATE INDEX IF NOT EXISTS idx_bookings_user_date     ON bookings (user_id, booking_date);
CREATE INDEX IF NOT EXISTS idx_bookings_recurrence    ON bookings (recurrence_group_id);

-- -----------------------------------------------------------------------------
-- 2. DML: Parameterized Upsert (PostgreSQL ON CONFLICT)
-- -----------------------------------------------------------------------------

INSERT INTO users (id, name, email, department, role, active)
VALUES ('USR-1001', 'Charlie Admin', 'admin@bookmg.com', 'IT', 'ROLE_ADMIN', TRUE)
ON CONFLICT (id) DO UPDATE SET
    name = EXCLUDED.name,
    department = EXCLUDED.department,
    role = EXCLUDED.role,
    active = EXCLUDED.active,
    updated_at = CURRENT_TIMESTAMP;

-- -----------------------------------------------------------------------------
-- 3. Core Queries (Joins, Overlap Detection, Anti-Join, Aggregations)
-- -----------------------------------------------------------------------------

-- Q1: Interval overlap conflict detection (half-open [start, end) rule)
SELECT b.id, b.user_id, b.start_time, b.end_time, b.status
FROM bookings b
WHERE b.resource_id = 'RES-1001'
  AND b.booking_date = DATE '2026-12-15'
  AND b.status IN ('CONFIRMED', 'PENDING_APPROVAL')
  AND b.start_time < TIME '11:30:00'
  AND b.end_time   > TIME '10:00:00';

-- Q2: Full booking schedule with 3-table INNER JOIN (bookings + users + resources)
SELECT b.id, b.booking_date, b.start_time, b.end_time, b.status, b.purpose,
       u.name AS booked_by, u.department, u.role,
       r.name AS resource_name, r.type AS resource_type, r.location
FROM bookings b
INNER JOIN users u     ON b.user_id = u.id
INNER JOIN resources r ON b.resource_id = r.id
ORDER BY b.booking_date ASC, b.start_time ASC;

-- Q3: Dynamic multi-criteria resource availability search (NOT EXISTS anti-join)
SELECT r.id, r.name, r.type, r.capacity, r.location, r.restricted
FROM resources r
WHERE r.active = TRUE
  AND r.capacity >= 10
  AND NOT EXISTS (
      SELECT 1
      FROM bookings b
      WHERE b.resource_id = r.id
        AND b.booking_date = DATE '2026-12-15'
        AND b.status IN ('CONFIRMED', 'PENDING_APPROVAL')
        AND b.start_time < TIME '12:00:00'
        AND b.end_time   > TIME '10:00:00'
  )
ORDER BY r.capacity ASC, r.name ASC;

-- Q4: Department utilization summary (GROUP BY + EXTRACT(EPOCH) + HAVING)
SELECT u.department,
       COUNT(b.id) AS total_bookings,
       SUM(CASE WHEN b.status = 'CONFIRMED' THEN 1 ELSE 0 END) AS confirmed_count,
       ROUND(CAST(SUM(EXTRACT(EPOCH FROM (b.end_time - b.start_time)) / 3600.0) AS NUMERIC), 2) AS total_hours_booked
FROM bookings b
INNER JOIN users u ON b.user_id = u.id
WHERE b.status IN ('CONFIRMED', 'PENDING_APPROVAL')
GROUP BY u.department
HAVING COUNT(b.id) >= 1
ORDER BY total_hours_booked DESC;

-- Q5: Resource utilization ranking including unused rooms (LEFT JOIN + COALESCE)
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
ORDER BY total_hours DESC, r.name ASC;

-- Q6: Pending approvals queue ordered chronologically
SELECT b.id, b.booking_date, b.start_time, b.end_time, b.purpose,
       u.name AS requester_name, u.department,
       r.name AS resource_name, r.restricted
FROM bookings b
INNER JOIN users u     ON b.user_id = u.id
INNER JOIN resources r ON b.resource_id = r.id
WHERE b.status = 'PENDING_APPROVAL'
ORDER BY b.booking_date ASC, b.start_time ASC;
