# BookMg - Enterprise Meeting Room & Resource Booking Platform

A production-grade, microservice-based enterprise resource booking platform built with **Java 17+**, **Spring Boot 3.3.5**, **Spring Cloud 2023.0.3**, **PostgreSQL / H2**, and **React 18 + Vite**.

---

## 1. System Architecture

BookMg implements a microservices architecture adhering to strict bounded contexts, single responsibility, and the **Database-per-Service** pattern.

```
                              [ React 18 + Vite Frontend ]
                                     (Port: 5173)
                                          │
                                          ▼ HTTP / REST
                            [ Spring Cloud API Gateway ]
                                     (Port: 8080)
                     (JWT Auth Gateway Filter, CORS & Routing)
                                 /        |        \
             ┌──────────────────┘         │         └──────────────────┐
             ▼                            ▼                            ▼
    [ Auth Service ]            [ Resource Service ]          [ Booking Service ]
      (Port: 8081)                 (Port: 8082)                  (Port: 8083)
            │                            │                             │
            │ Feign                      │                             │ Feign Client
            │                            └─────────────────────────────┤ (Resource Validation)
            ▼                                                          ▼
      [(auth_db)]                      [(resource_db)]              [(booking_db)]
   PostgreSQL / H2                  PostgreSQL / H2               PostgreSQL / H2
```

---

## 2. Microservice Modules

| Module | Service | Port | Responsibilities |
|---|---|---|---|
| [`api-gateway`](file:///d:/projects/BookMg/api-gateway) | API Gateway | 8080 | Centralized routing, CORS, JWT token validation & claim injection, OpenAPI aggregation |
| [`auth-service`](file:///d:/projects/BookMg/auth-service) | Auth & User Directory | 8081 | Authentication, JJWT 0.12.6 issuance, users, roles, departments |
| [`resource-service`](file:///d:/projects/BookMg/resource-service) | Resource Service | 8082 | Resource catalog (rooms, labs, equipment), capacities, locations, JPA Specification dynamic filtering |
| [`booking-service`](file:///d:/projects/BookMg/booking-service) | Booking & Approvals | 8083 | Single & recurring bookings, atomic conflict detection, approval policy engine, 15-min auto-release scheduler, Java Streams analytics |
| [`frontend`](file:///d:/projects/BookMg/frontend) | Web App (React) | 5173 | Glassmorphic React 18 SPA: catalog, booking modal, availability grid, my bookings, approvals dashboard, metrics |

---

## 3. Seed Users & Test Credentials

Each service pre-seeds test data automatically on startup for zero-friction testing:

| Email | Password | Role | Department | Access / Privileges |
|---|---|---|---|---|
| `admin@bookmg.com` | `admin123` | `ROLE_ADMIN` | IT | Full enterprise access, resource creation, global approvals |
| `manager@bookmg.com` | `manager123` | `ROLE_MANAGER` | ENGINEERING | Books rooms, approves Engineering department restricted requests |
| `user@bookmg.com` | `user123` | `ROLE_EMPLOYEE` | ENGINEERING | Standard room bookings & calendar views |
| `hr@bookmg.com` | `hr123` | `ROLE_MANAGER` | HR | Books rooms, approves HR department restricted requests |
| `sales@bookmg.com` | `sales123` | `ROLE_EMPLOYEE` | SALES | Standard room bookings & sales meetings |

---

## 4. API Endpoints Overview

All APIs are accessible through the centralized Gateway on `http://localhost:8080`:

### Auth & User Directory (`auth-service`)
- `POST /api/v1/auth/register` - Create new user account
- `POST /api/v1/auth/login` - Authenticate and acquire signed JWT
- `GET /api/v1/auth/me` - Retrieve authenticated user profile
- `GET /api/v1/users` - List users with department filters
- `GET /api/v1/users/{id}` - Retrieve user details by ID

### Resource Catalog (`resource-service`)
- `GET /api/v1/resources` - Dynamic search (filters: `type`, `minCapacity`, `search`, `restricted`)
- `GET /api/v1/resources/{id}` - Get resource details and amenities
- `POST /api/v1/resources` - Create new resource (`ROLE_ADMIN` only)
- `PUT /api/v1/resources/{id}` - Update resource (`ROLE_ADMIN` only)
- `DELETE /api/v1/resources/{id}` - Delete resource (`ROLE_ADMIN` only)

### Bookings, Approvals & Reports (`booking-service`)
- `POST /api/v1/bookings` - Create booking (single or recurring with atomic conflict checking)
- `GET /api/v1/bookings/{id}` - Get booking reservation details
- `GET /api/v1/bookings/my` - List current user's reservations
- `GET /api/v1/bookings/resource/{id}` - List bookings for a resource within time window
- `DELETE /api/v1/bookings/{id}` - Cancel a single booking
- `DELETE /api/v1/bookings/series/{recurrenceGroupId}` - Cancel an entire recurring series
- `POST /api/v1/bookings/{id}/checkin` - Confirm attendance within ±15 min window
- `GET /api/v1/bookings/availability` - Real-time slot availability grid for a date
- `GET /api/v1/approvals/pending` - Pending approval queue for managers & admins
- `POST /api/v1/approvals/{id}/approve` - Approve restricted booking
- `POST /api/v1/approvals/{id}/reject` - Reject restricted booking with note
- `GET /api/v1/reports/utilisation` - Enterprise resource utilization analytics via Java Streams

---

## 5. Quick Start

### Option A: Local Run with In-Memory H2 (Default)
Each service runs independently with zero external dependencies in `h2` mode:

```bash
# 1. Build and test all backend microservices (32 tests)
mvn clean test

# 2. Start services in separate terminals:
mvn spring-boot:run -pl auth-service
mvn spring-boot:run -pl resource-service
mvn spring-boot:run -pl booking-service
mvn spring-boot:run -pl api-gateway

# 3. Start the React Frontend:
cd frontend
npm install
npm run dev
# Visit http://localhost:5173
```

### Option B: Docker Compose (PostgreSQL Database-per-Service)
```bash
# Package service JARs
mvn clean package -DskipTests

# Start PostgreSQL and all microservices
docker compose up --build -d

# Visit:
# Web UI:       http://localhost:5173
# API Gateway:  http://localhost:8080
# Swagger UI:   http://localhost:8080/swagger-ui.html
```

---

## 6. Implementation Status & Daily Progress

### Day 1: Project Architecture & Backlog Setup
- [x] **PHASE 0: Repo Scaffold, Parent POM, Module Skeletons, Docker-Compose, Database Schemas**
- [x] **Product Backlog & Agile Requirements Analysis (FR1–FR8 User Stories, 36 Story Points, DoD)**

### Day 2: Foundational Microservices
- [x] **PHASE 1: Auth Service (Entities, JWT 0.12.6, Register/Login, Seed Data, Security Filters, Integration Tests)**
- [x] **PHASE 2: Resource Service (Resource Catalog CRUD, Dynamic JPA Specification Filters, Amenities, Integration Tests)**

### Day 3: Core Scheduling, Concurrency & API Gateway
- [x] **PHASE 3: Booking Service Core (TimeSlot record, Entities, Atomic Interval Conflict Detection, Feign Client, Tests)**
- [x] **PHASE 4: Recurrence Strategy & Series Cancellation (Daily, Weekly, Bi-weekly, Monthly with 3-Month Cap)**
- [x] **PHASE 5: Approvals Workflow (Policy Factory, Restricted Assets, Manager/Admin routing)**
- [x] **PHASE 6: Check-in & @Scheduled Auto-Release (±15-min Window, Anti-Ghost-Booking Engine)**
- [x] **PHASE 7: Availability Endpoint & Utilisation Reports (Continuous Grid & Java Streams Analytics)**
- [x] **PHASE 8: API Gateway (Centralized Routing, Reactive JWT Validation, OpenAPI Aggregation)**
- [x] **PHASE 10: Dockerization, CONCEPTS.md Architecture Guide & Microservice Verification**

### Day 4: Core Java Domain Entities & Encapsulation
- [x] **Three Core Domain Models (`User`, `Resource`, `Booking`)**:
  - **Encapsulation & Validation**: All private fields with defensive validation (non-blank names, email validation, positive capacities, time interval validity).
  - **Constructor Chaining**: Chained constructors using `this(...)` to eliminate redundant field initialization.
  - **Static ID Generators**: Synchronized auto-incrementing counters generating sequential enterprise IDs (`USR-1001`, `RES-1001`, `BKG-1001`).
  - **Standard Object Contracts**: Robust `equals()`, `hashCode()`, and `toString()` implementations based on unique identity.
  - **Natural Ordering**: `Booking implements Comparable<Booking>` sorting chronologically by date and start time.
  - **Unit Testing**: 10 comprehensive tests in `Day4EntityModelTest`.

### Day 5: BaseEntity, Role Hierarchy & Strategy Pattern (Feature Branch + PR Merge)
- [x] **Abstract `BaseEntity`**: Foundation class managing `id`, audit timestamps (`createdAt`, `updatedAt`), active state, and common entity identity.
- [x] **Polymorphic Role Hierarchy**:
  - Abstract base `User` with dynamic dispatch methods: `getRole()`, `canApproveBookings()`, `getMaxBookingHours()`, `displayRoleSummary()`.
  - Concrete subclasses: `Employee` (4h cap, non-approver), `Manager` (8h cap, department approver), and `Admin` (24h cap, global approver).
  - Specialized resource subclasses: `MeetingRoom` (room number, video conferencing) and `Equipment` (serial number, portability).
- [x] **Strategy Pattern**:
  - `ApprovalStrategy` interface with `AutoApprovalStrategy` (instant confirmation) and `ManagerApprovalStrategy` (routes restricted rooms to `PENDING_APPROVAL`, respects Admin override).
  - `ApprovalPolicyEngine` dynamic context resolver.
  - `RecurrenceStrategy` with `DailyRecurrenceStrategy` and `WeeklyRecurrenceStrategy`.
- [x] **Git Feature Branch & PR Merge**:
  - Developed on dedicated branch `feature/day-5-role-hierarchy-strategy`.
  - Merged into `main` via PR simulation (`git merge --no-ff`) with merge commit `7432387`, preserving full branch history.
  - **Unit Testing**: 8 tests in `Day5HierarchyAndStrategyTest`.

### Day 6: Custom Exception Package, 2 Business Rules & Resilient Console Menu
- [x] **Custom Exception Hierarchy (`com.bookmg.core.exception`)**:
  - Checked Exception: `BookingConflictException` (holds conflicting reservation ID, resource ID, and requested slot).
  - Unchecked Exceptions: `InvalidBookingException` (holds error code and policy rule reason), `ResourceNotFoundException`, and `UnauthorizedBookingException`.
- [x] **Enforcement of 2 Core Business Rules in `BookingService`**:
  - **Business Rule 1 (Double-Booking / Interval Overlap Conflict)**:
    Interval overlap check ($S_1 < E_2 \land E_1 > S_2$). Adjacent slots accepted without conflict; overlaps reject with checked `BookingConflictException`.
  - **Business Rule 2 (Operational Bounds, Duration & Role Caps)**:
    Enforces business operating hours (08:00–20:00), non-past dates, 90-day advance ceiling, minimum 15-minute slot duration, and role-based maximum reservation hours. Violations reject with unchecked `InvalidBookingException`.
- [x] **Interactive Console Menu with Full Error Recovery (`ConsoleMenu`)**:
  - Multi-tier `try-catch` blocks catching custom checked and unchecked exceptions.
  - Formatted error banners returning gracefully to the main menu prompt without crashing or dropping state.
  - Option 7 automated demonstration exercising all 5 failure modes and proving immediate recovery.
- [x] **Unit Testing**: 12 tests in `Day6ExceptionsAndBusinessRulesTest`.

### Day 7: Collections (List, Set, Queue) & FR1–FR3 in Console Application
- [x] **Collections Integration (List, Set, Queue)**:
  - **`List<Resource>` & `List<User>`**: Dynamic sequential catalogs in `ResourceService` and `UserService`.
  - **`Set<String> registeredEmails`**: In `UserService`, enforcing global email uniqueness across all users; duplicate attempts throw `IllegalArgumentException`.
  - **`Set<String> locations` & `Set<ResourceType> types`**: In `ResourceService`, returning duplicate-free collections.
  - **`Queue<Booking> waitlistQueue`**: In `BookingService`, managing waitlisted reservations via FIFO `ArrayDeque<Booking>`. Automatically promotes waitlisted bookings when overlapping active reservations are cancelled.
- [x] **Implementation of FR1–FR3 in Console Application**:
  - **FR1 (User Authentication & RBAC)**: Active user session switching, profile inspection (role, max hours, approver status), and user registration with unique email validation.
  - **FR2 (Resource Catalog & Asset Management)**: Administrative asset creation (`addResource`) and decommissioning (`deleteResource`) enforcing `ROLE_ADMIN` access control; non-admin attempts throw `UnauthorizedBookingException`.
  - **FR3 (Dynamic Resource Search & Multi-Criteria Filtering)**: Dynamic search engine filtering by `ResourceType`, minimum capacity, location keyword, and restriction status.
- [x] **Unit Testing**: 10 tests in `Day7CollectionsAndFr1To3Test`.

### Day 8: Map Lookups, Sorted Reports (TreeMap + Map.merge), 2 Comparators & FR4–FR6
- [x] **Map-Based Lookups & Groupings**:
  - `Map<String, List<Booking>>` indexing reservations by Resource ID and User ID for fast slot retrieval.
- [x] **Sorted Department Report via `TreeMap` & `Map.merge()`**:
  - `getDepartmentBookingSummary()` computing aggregated department statistics (total bookings, confirmed, pending, cancelled, hours).
  - Guarantees natural alphabetical ordering of department keys via `TreeMap<String, DepartmentBookingStats>`.
- [x] **2 Domain Comparators (`com.bookmg.core.util`)**:
  - **Comparator 1 (`ResourceComparators.BY_CAPACITY_DESC_THEN_NAME`)**: Orders physical assets by capacity descending (largest facilities first), with secondary alphabetical name tie-breaking.
  - **Comparator 2 (`BookingComparators.BY_DURATION_DESC_THEN_DATE`)**: Orders reservations by duration in minutes descending, with secondary chronological date/time tie-breaking.
- [x] **Implementation of FR4–FR6 in Console Application**:
  - **FR4 (Atomic Reservation & Conflict Detection)**: Single-slot booking with continuous interval overlap detection.
  - **FR5 (Recurring Meetings Engine & Series Management)**: Strategy-driven series creation (`DailyRecurrenceStrategy`, `WeeklyRecurrenceStrategy`) bounded by 90-day ceiling with atomic batch conflict validation; bulk series cancellation via `recurrenceGroupId`.
  - **FR6 (Multi-Tier Approval Policy Engine for Restricted Assets)**: Review, approval, and rejection of restricted bookings with audit reasons and role-based authority checks.
- [x] **Unit Testing**: 6 tests in `Day8MapsAndComparatorsTest`.

### Day 9: Generic CrudRepository<T, ID> & CSV Seed Data Loading (Try-With-Resources)
- [x] **Generic Repository Abstraction (`CrudRepository<T, ID>`)**:
  - Declares standard data contracts: `save`, `findById`, `findAll`, `existsById`, `deleteById`, `count`, `clear`.
  - Implemented by `InMemoryRepository<T extends BaseEntity> implements CrudRepository<T, String>` using `ConcurrentHashMap`.
  - Reused polymorphically for all three core entities: `User`, `Resource`, and `Booking`.
- [x] **CSV Seed Data Loading (`data/users.csv`, `data/resources.csv`)**:
  - Sample records across all roles (`ADMIN`, `MANAGER`, `EMPLOYEE`) and resource categories (`MEETING_ROOM`, `CONFERENCE_ROOM`, `EXECUTIVE_BOARDROOM`, `TRAINING_LAB`, `AV_EQUIPMENT`).
  - `CsvDataService` utilizing `Files.newBufferedReader(path, StandardCharsets.UTF_8)` within try-with-resources for deterministic stream closure.
  - Contextual error handling via `CsvParseException` retaining 1-based line numbers and file paths.
  - Option 14 in console menu to reload seed data from CSV on demand.
- [x] **Unit Testing**: 6 tests in `Day9GenericsAndCsvRepositoryTest`.

### JDBC & PostgreSQL Database Integration (`bookmg-core`)
- [x] **Pure JDBC Infrastructure (`com.bookmg.core.jdbc`)**:
  - `DatabaseConfig` & `db.properties`: Resolves PostgreSQL connection settings (`jdbc:postgresql://localhost:5432/bookmg_core`) with overrides via `BOOKMG_DB_URL`, `BOOKMG_DB_USER`, `BOOKMG_DB_PASSWORD`, or `-Dbookmg.db.*` system properties.
  - `ConnectionManager`: Explicit PostgreSQL JDBC driver (`org.postgresql.Driver`) loading, `DriverManager` connections, `executeInTransaction(...)` (`setAutoCommit(false)` / `commit()` / `rollback()`), and `DatabaseMetaData` inspection.
  - `JdbcSchemaInitializer`: Executes DDL via `Statement` to create `users`, `resources`, and `bookings` tables with foreign keys, check constraints, and indexes.
  - `DatabaseException`: Unchecked wrapper preserving `SQLException` `SQLState` and vendor error code.
- [x] **JDBC DAOs & Relational SQL Queries (`com.bookmg.core.repository.jdbc`)**:
  - `JdbcUserRepository`: `PreparedStatement` CRUD, email/department lookups, and transactional batch inserts (`addBatch()` / `executeBatch()`).
  - `JdbcResourceRepository`: Polymorphic `MeetingRoom` / `Equipment` / `Resource` persistence, dynamic `LIKE` search, `SELECT DISTINCT` locations, and `NOT EXISTS` slot availability anti-join.
  - `JdbcBookingRepository`: 3-table `INNER JOIN` hydration, SQL interval overlap check (`start_time < ? AND end_time > ?`), bulk series `UPDATE`, and `Savepoint` transactional batch persistence.
  - `JdbcAnalyticsDao`: `GROUP BY` / `HAVING` / `EXTRACT(EPOCH FROM ...)` department utilization report, `LEFT JOIN` / `COALESCE` resource ranking, and `ResultSetMetaData` dynamic query inspector.
- [x] **SQL Script & Tests**:
  - Reference DDL & queries in [`bookmg-core/sql/bookmg_postgres_schema_and_queries.sql`](file:///d:/projects/BookMg/bookmg-core/sql/bookmg_postgres_schema_and_queries.sql).
  - 6 JDBC integration tests in `JdbcRepositoryAndQueriesTest` (verified using H2 in PostgreSQL compatibility mode, plus live PostgreSQL 19 verification).

---

## 7. Running the Core Java Application & PostgreSQL

```bash
# Compile and run all 58 Core Java & JDBC tests:
mvn clean test -pl bookmg-core

# Launch the interactive console menu in In-Memory mode (Options 0–15):
mvn exec:java -pl bookmg-core

# Or run the Windows batch script:
.\run_core_menu.bat
```

### Running `bookmg-core` & Microservices with Local PostgreSQL

1. **Start PostgreSQL** on port `5432` (databases: `bookmg_core`, `auth_db`, `resource_db`, `booking_db`, user `postgres`, password `postgres`):
   ```powershell
   postgres -D "$env:USERPROFILE\scoop\apps\postgresql\current\data"
   ```
2. **Initialize / query `bookmg_core`** (optional manual script: [`bookmg-core/sql/bookmg_postgres_schema_and_queries.sql`](file:///d:/projects/BookMg/bookmg-core/sql/bookmg_postgres_schema_and_queries.sql); `JdbcSchemaInitializer` also creates tables automatically on startup).
3. **Configure credentials** in [`bookmg-core/src/main/resources/db.properties`](file:///d:/projects/BookMg/bookmg-core/src/main/resources/db.properties) (defaults: `user=postgres`, `password=postgres`) or via environment variables:
   ```powershell
   $env:BOOKMG_STORAGE = "postgres"
   $env:BOOKMG_DB_URL = "jdbc:postgresql://localhost:5432/bookmg_core"
   $env:BOOKMG_DB_USER = "postgres"
   $env:BOOKMG_DB_PASSWORD = "postgres"
   ```
4. **Launch `bookmg-core` in JDBC mode** (select **Option 15** in the menu to inspect `DatabaseMetaData` and run SQL analytics queries):
   ```powershell
   mvn exec:java -pl bookmg-core "-Dexec.args=--jdbc"
   ```
5. **Run the Spring Boot microservices with PostgreSQL** (`auth_db`, `resource_db`, `booking_db` configured in each service's `application-postgres.yml`):
   ```powershell
   $env:SPRING_PROFILES_ACTIVE = "postgres"
   mvn spring-boot:run -pl auth-service
   mvn spring-boot:run -pl resource-service
   mvn spring-boot:run -pl booking-service
   mvn spring-boot:run -pl api-gateway
   ```

---

## 8. CI/CD, Testing & Online Docker Compose Deployment

- **Backend Tests + Coverage**: `mvn test jacoco:report` (unit/integration tests + `@Testcontainers(disabledWithoutDocker = true)` PostgreSQL integration tests in `BookMgCorePostgresContainerTest`, `AuthPostgresContainerTest`, and `BookingPostgresContainerTest`).
- **Frontend Tests**: `cd frontend && npm run lint && npm test && npm run build` (Vitest + React Testing Library).
- **Playwright E2E Suite**: `cd e2e && npm install && npm run test:e2e`.
- **GitHub Actions Pipeline**: [`.github/workflows/ci-cd.yml`](file:///d:/projects/BookMg/.github/workflows/ci-cd.yml) runs `backend-ci`, `frontend-ci`, `e2e-docker-smoke`, publishes all 5 images to `ghcr.io`, and auto-deploys via [`docker-compose.prod.yml`](file:///d:/projects/BookMg/docker-compose.prod.yml) when `vars.DEPLOY_ENABLED == 'true'`.
- **Server Setup**: Copy [`.env.example`](file:///d:/projects/BookMg/.env.example) to `/opt/bookmg/.env` on your Docker host with a strong `POSTGRES_PASSWORD` and `JWT_SECRET`, and keep `CORS_ALLOWED_ORIGINS=*` for any platform-generated URL.

For in-depth architectural and concurrency details, please consult [CONCEPTS.md](file:///d:/projects/BookMg/CONCEPTS.md).
