# Sprint 6 — Project Management Foundation

**Implementation and verification completed:** 2026-12-16. **Git integration:** pending. Java 21, Spring Boot 4.1.0, PostgreSQL 17, Hibernate, Flyway, Maven, H2, Postman.

## 1. Goals and scope

Introduce projects owned by employees, create and retrieve projects, update project information independently of lifecycle state, and enforce lifecycle rules. Preserve historical records. Extend the existing employee-service rather than introducing a distributed service prematurely. Task management, authorization, pagination for projects and concurrency protection remain future work.

## 2. Domain model and database design

An employee can own many projects; each project has exactly one owner. The foreign key lives on the many side (`projects.owner_id`). A separate collection on Employee is not necessary to implement this unidirectional relationship.

| Column | Type | Rule |
|---|---|---|
| id | BIGINT identity | Primary key |
| project_key | VARCHAR(30) | Required, case-insensitive unique |
| name | VARCHAR(150) | Required |
| description | VARCHAR(2000) | Optional |
| owner_id | BIGINT | Required FK to employees.id |
| status | VARCHAR(20) | Required, default PLANNED, CHECK |
| start_date | DATE | Optional |
| end_date | DATE | Optional, not before start when both present |

The surrogate ID identifies the row; the business key identifies the project in business conversations. PUT deliberately excludes the key and lifecycle status. No project DELETE endpoint was introduced.

### Flyway V3

`src/main/resources/db/migration/V3__project_management.sql` creates the projects table without modifying existing employee rows. It includes `fk_projects_owner`, `chk_projects_status`, `chk_projects_dates`, unique index `uk_projects_project_key_ci` on `LOWER(project_key)`, and index `idx_projects_owner_id`.

```sql
CREATE UNIQUE INDEX uk_projects_project_key_ci
    ON projects (LOWER(project_key));
```

The expression index prevents two keys differing only in case. The repository existence check gives an early friendly error but cannot eliminate a race between two concurrent inserts; the database is the final uniqueness authority. The owner index supports owner-based queries; an FK does not automatically create this referencing-side index in PostgreSQL.

The date constraint allows either date to be null. It does not impose a requirement to start today or to complete after the end date. SQL CHECK constraints restrict values, not the history of transitions between values.

Flyway owns schema evolution; Hibernate maps and validates the schema. Do not edit an applied migration: introduce V4 if a schema change is required. V3 is verified on `nexus_flyway_test`; application of V3 to original `nexus` is not verified. Back up and verify restoration before migrating the original database.

## 3. JPA mapping and persistence

```java
@ManyToOne(fetch = FetchType.LAZY, optional = false)
@JoinColumn(name = "owner_id", nullable = false)
private Employee owner;

@Enumerated(EnumType.STRING)
@Column(nullable = false, length = 20)
private ProjectStatus status = ProjectStatus.PLANNED;
```

`optional=false` expresses the required association in JPA; `nullable=false` describes the column mapping; the actual database FK and NOT NULL constraints enforce persistence integrity. LAZY allows the provider to defer loading the owner. Accessing owner data can trigger a SELECT. Do not assume lazy loading eliminates all extra queries. Map the response inside the service transaction, particularly with Open Session in View disabled.

Enum STRING persists names instead of ordinal positions. Reordering enum constants therefore does not change existing stored meanings. Renaming a constant still requires a coordinated migration. Java initializes new entities to PLANNED; the database default applies when an INSERT omits the status column. Neither replaces the other.

`LocalDate` represents a calendar date without time or timezone, appropriate for project start/end dates. Use `isBefore` for comparisons and guard nullable values.

## 4. DTOs and modern Java

CreateProjectRequest and UpdateProjectRequest are JavaBeans in the implemented code. ProjectResponse and UpdateProjectStatusRequest are records. Preserve existing DTOs rather than refactoring for consistency alone. Use records for suitable new DTOs; keep JPA entities and Spring services/controllers ordinary classes.

```java
public record UpdateProjectStatusRequest(
    @NotNull(message = "Project status is required")
    ProjectStatus status
) {}
```

Records generate component accessors (`status()` rather than `getStatus()`), a canonical constructor, value-based equals/hashCode and toString. Their components are final, but records are only shallowly immutable: a mutable component can still be modified. Record equality is useful in Mockito verification of request values. Records are not a replacement for managed mutable JPA entities.

ProjectResponse contains id, projectKey, name, description, ownerId, status, startDate and endDate. Returning a DTO instead of the entity avoids exposing persistence internals and unnecessary employee details.

### Validation boundaries

Create key: `@NotBlank`, `@Size(max=30)`, `@Pattern(regexp="^[A-Z][A-Z0-9_-]*$")`. Name: nonblank and max 150; description: max 2000; ownerId: nonnull. Update validates name, description and ownerId but does not accept key or status as editable fields. `@Valid` triggers Bean Validation after deserialization. Cross-field date ordering and owner eligibility belong to service logic; the database also enforces date ordering.

## 5. Repository and service design

```java
public interface ProjectRepository extends JpaRepository<Project, Long> {
    boolean existsByProjectKeyIgnoreCase(String projectKey);
}
```

Spring Data derives the query from the method name. `findById` returns Optional; `orElseThrow` converts absence to a domain-specific exception. Constructor injection supplies repository dependencies and makes service unit testing straightforward.

Create checks duplicate key, finds owner, rejects non-ACTIVE owner, validates dates, constructs and saves the entity, maps response. Update finds the project and requested owner, validates owner and dates, then changes the managed entity. Reads use `@Transactional(readOnly = true)` and map to DTOs.

```java
return projectRepository.findAll().stream()
    .map(this::mapToResponse)
    .toList();
```

Streams express transformation without an explicit loop. The method reference calls the mapping method for each project; `toList()` returns an unmodifiable list. No ordering is promised by findAll without a Sort; no pagination is implemented here.

### Transactions and dirty checking

Within a write transaction, a project loaded through the repository is managed. Changing its fields is detected by Hibernate at flush. An explicit save is not required for that managed entity. Flush sends SQL; commit makes the transaction durable. A runtime exception normally triggers rollback under Spring's default rules. A read-only transaction is an optimization hint, not a security boundary.

Observed lifecycle SQL included project SELECT, owner SELECT when needed, and UPDATE for valid transitions. Default Hibernate UPDATE may include unchanged columns. Rejected transitions showed no update in the observed log. Mockito `verify(..., never()).save(...)` alone cannot prove that Hibernate will not flush a dirty entity; manual PostgreSQL checks complement unit tests.

## 6. Lifecycle state machine

| Current | Allowed next states |
|---|---|
| PLANNED | ACTIVE, CANCELLED |
| ACTIVE | COMPLETED, CANCELLED |
| COMPLETED | None |
| CANCELLED | None |

Same-state requests are rejected. Activation additionally requires an ACTIVE employee owner. Creation and information update require an ACTIVE requested owner. An existing owner can subsequently resign; the current implementation does not automatically cancel or reassign projects. Completion and cancellation do not require an active owner. Do not describe this as a global invariant that every ACTIVE project always has an ACTIVE owner.

```java
private boolean isValidStatusTransition(ProjectStatus currentStatus,
                                        ProjectStatus requestedStatus) {
    return switch (currentStatus) {
        case PLANNED -> requestedStatus == ProjectStatus.ACTIVE
                     || requestedStatus == ProjectStatus.CANCELLED;
        case ACTIVE -> requestedStatus == ProjectStatus.COMPLETED
                    || requestedStatus == ProjectStatus.CANCELLED;
        case COMPLETED, CANCELLED -> false;
    };
}
```

A switch expression returns a value. Arrow labels do not fall through; grouped labels share a result. Exhaustive enum cases allow the compiler to flag a newly added state that is not handled. Unlike a switch statement with a permissive default, this makes domain changes explicit. Java 21 supports this syntax (switch expressions became permanent in Java 14).

Status update loads the project, validates the transition, checks owner eligibility for activation, calls `setStatus`, and maps the response. No new migration was needed for the endpoint because V3 already defines status storage. `@Transactional` alone does not prevent concurrent conflicting transitions; optimistic locking and cross-aggregate consistency are deferred.

## 7. REST API contracts

Base URL `http://localhost:8080/api/projects`.

| Method | Path | Success |
|---|---|---|
| POST | /api/projects | 201, Location header |
| GET | /api/projects/{id} | 200 |
| GET | /api/projects | 200, array |
| PUT | /api/projects/{id} | 200 |
| PATCH | /api/projects/{id}/status | 200 |

POST creates a resource; PUT replaces the editable information; PATCH changes the lifecycle field under business rules. This PATCH rejects repeated states, so a repeated successful transition does not necessarily return the same HTTP status. The response includes the updated project.

Example creation (use an existing ACTIVE owner and unused key):

```json
{"projectKey":"EXAMPLE-A","name":"Example project","description":"Learning example","ownerId":1,"startDate":"2026-11-01","endDate":"2027-06-30"}
```

Example PUT body:

```json
{"name":"Updated project","description":"Updated description","ownerId":1,"startDate":"2026-11-01","endDate":"2027-06-30"}
```

Example PATCH body: `{"status":"ACTIVE"}`. Use Postman Body → raw → JSON and Content-Type application/json. Never reset terminal projects merely to repeat a test; create disposable projects in the scratch database.

## 8. Error handling and API hardening

| Failure | HTTP |
|---|---|
| Missing project or employee | 404 |
| Duplicate project key | 409 |
| Forbidden lifecycle transition | 409 |
| Ineligible owner or invalid date range | 400 |
| Missing/null status | 400 |
| Unsupported enum or malformed JSON | 400 |

Request processing order: HTTP JSON → Jackson deserialization → Bean Validation → controller/service business logic → persistence. An unsupported enum fails before `@NotNull` can run. Missing/null status can deserialize but fails Bean Validation. A valid enum can still fail business rules.

Test 9 initially returned HTTP 400 with a full stack trace. The correction prescribed after the December 1 source snapshot was a global `HttpMessageNotReadableException` handler returning a safe message rather than `ex.getMessage()`:

```java
@ExceptionHandler(HttpMessageNotReadableException.class)
public ResponseEntity<Map<String, String>> handleHttpMessageNotReadable(
        HttpMessageNotReadableException ex) {
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(Map.of("error", "Bad Request",
            "message", "Invalid request body or unsupported field value"));
}
```

The prescribed common error settings were `server.error.include-stacktrace=never`, `server.error.include-exception=false`, `server.error.include-message=never`, and `server.error.include-binding-errors=never`. Verify their actual final placement locally; the reviewed archive predates this correction. Default error settings and explicit exception handlers are different mechanisms. Custom messages are not suppressed by default error settings. Map.of does not promise property ordering. Final Postman responses confirm the safe handler behavior for tested malformed requests; this is not a comprehensive security audit.

## 9. Testing strategy and evidence

Service unit tests mock repositories and exercise business rules, including allowed transitions, terminal states, repeated states, missing projects and resigned owners. Controller tests use MockMvc and a mocked service to verify request binding, validation, HTTP codes and JSON response. `verifyNoInteractions(projectService)` confirms that invalid JSON does not reach the service. `jsonPath("$.trace").doesNotExist()` checks the response contract.

H2 test profile uses in-memory database, Hibernate create-drop and Flyway disabled. MVC slices do not need a real database. H2 cannot establish PostgreSQL-specific migration behavior. Manual PostgreSQL verification fills part of that gap; future Testcontainers tests should exercise real migrations.

| Milestone | Tests passed |
|---|---:|
| Sprint 5 | 37 |
| Project information update | 60 |
| Lifecycle tests initially incomplete | 64 |
| All lifecycle tests added | 74 |
| Final API hardening | 76 |

The initial lifecycle suite ran 14 project service tests instead of 24 because ten new tests were omitted. Adding them resolved the count discrepancy. Final `mvn clean verify` on 2026-12-16: 76 tests, zero failures/errors/skips, BUILD SUCCESS, 39.124 seconds, executable `employee-service-0.0.1-SNAPSHOT.jar` packaged. ProjectServiceTest ran 24 tests; expected ProjectControllerTest count is 15 after two additional tests (the final excerpt does not show that class count). Maven was executed locally by the learner, not independently by the assistant.

### Final Postman scenarios

| # | Scenario | Observed result |
|---|---|---|
| 1 | PLANNED → CANCELLED | CANCELLED |
| 2 | CANCELLED → ACTIVE | 409 |
| 3 | PLANNED → ACTIVE | ACTIVE |
| 4 | ACTIVE → CANCELLED | CANCELLED |
| 5 | PLANNED → PLANNED | 409 |
| 6 | PLANNED → COMPLETED | 409 |
| 7 | Missing status | 400 |
| 8 | Null status | 400 |
| 9 | Unsupported enum | 400, initially exposed trace |
| 10 | Missing project 999999 | 404 |
| 11 | Activate project with resigned owner | 400, remains PLANNED |
| 12 | Unsupported enum after correction | Safe Bad Request body |
| 13 | Malformed JSON after correction | Safe Bad Request body |
| 14 | Invalid transition after correction | Conflict body |

Earlier Postman tests also verified creation, retrieval, update, PLANNED → ACTIVE → COMPLETED and rejection of COMPLETED → ACTIVE. Final GET confirmed project 4 remained PLANNED. Tests 12–14 response bodies were supplied without explicit HTTP status lines; expected status codes are 400, 400 and 409 respectively.

### PostgreSQL verification

`SELECT current_database();` returned `nexus_flyway_test`. Flyway V1 initial schema, V2 employee lifecycle and V3 project management all reported success.

| ID | Key | Status | Owner | Owner status |
|---|---|---|---|---|
| 1 | NEXUS | COMPLETED | 1 | ACTIVE |
| 2 | LIFECYCLE-A | CANCELLED | 1 | ACTIVE |
| 3 | LIFECYCLE-B | CANCELLED | 1 | ACTIVE |
| 4 | LIFECYCLE-C | PLANNED | 1 | ACTIVE |
| 5 | LIFECYCLE-D | PLANNED | 9 | RESIGNED |

```sql
SELECT p.id, p.project_key, p.status AS project_status,
       p.owner_id, e.employment_status AS owner_status
FROM projects p JOIN employees e ON p.owner_id = e.id
ORDER BY p.id;
```

Safe run command from backend/employee-service (PowerShell):

```powershell
mvn spring-boot:run "-Dspring-boot.run.arguments=--spring.datasource.url=jdbc:postgresql://localhost:5432/nexus_flyway_test"
```

## 10. Deferred engineering work

- Optimistic locking (`@Version`) with a new migration and concurrent transaction tests; owner-status races need separate design.
- PostgreSQL integration tests with Testcontainers; verify unique constraint race handling.
- Authentication and authorization; secure configuration and credentials; consistent error DTO and production error settings.
- Project filtering, sorting, pagination and lifecycle audit logging.
- Mockito agent configuration for future JDK compatibility.

## 11. Revision questions

1. Why use a database unique index as well as an existence query? The database protects concurrent writes; the query provides early feedback.
2. Why does PUT not accept status? Lifecycle changes require distinct transition validation.
3. Why does an invalid enum bypass Bean Validation? Jackson cannot construct the DTO first.
4. Why is save unnecessary for a managed entity? Hibernate dirty checking flushes changes within the transaction.
5. Why does a transaction not solve lost updates? Atomicity does not imply protection against every concurrent read/write conflict.
6. Why keep a resigned employee's project? Historical relationships are preserved; activation is restricted separately.
7. Why not edit V3? Applied migration checksums and reproducible schema history must be preserved.

## 12. Closure and next sprint

Save this chapter and updated project context/journal before staging anything. Verify final source/configuration changes, Git branch and diff; exclude review archives, credentials and build output. Sprint 6 Git integration remains pending until actual merge and remote verification. Next planned learning phase after closure: Sprint 7 Task Management Foundation, with scope agreed before implementation. Do not assume V3 has migrated the original database.
