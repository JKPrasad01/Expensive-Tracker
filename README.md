# Expensive Tracker — Spring Boot Backend

Full-stack Expense Management and Role-Based Access Control (RBAC) API built with **Spring Boot 4.0.6**, **Java 21**, **Spring Security**, **JWT (`jjwt 0.12.7`)**, **Spring Data JPA / Hibernate**, **MySQL**, and **Caffeine**.

---

## Key Features

- **JWT Authentication & Session Lifecycle**
  - `POST /auth/register` — Registers a user (`ROLE_USER`), encodes password with BCrypt, seeds starter categories, and returns a signed JWT (`roles`, `userId`, `jti`, `iss`, `exp`).
  - `POST /auth/login` — Authenticates credentials with brute-force rate limiting (`LoginAttemptService`) and returns JWT + roles + `RESOURCE:ACTION` permissions.
  - `POST /auth/logout` — Revokes the token's `jti` via `TokenDenylistService` (Caffeine TTL cache).
  - `GET /auth/me` & `PUT /auth/profile` — View and update profile / password for the authenticated user.
- **Role-Based Access Control (RBAC)**
  - Method-level security (`@EnableMethodSecurity` + `@PreAuthorize("hasRole('ADMIN')")`) and route-level rules in `SecurityConfig`.
  - Normalized `Role` ↔ `ResourceAction` (`Resource` + `Action`) permission catalog seeded automatically on startup via `DataInitializer`.
  - Admin endpoints for User status/role management (`/users/**`), Roles (`/api/role/**`), Resources (`/api/v1/resources/**`), Actions (`/api/actions/**`), and Resource-Action permission mappings (`/api/permissions/**`).
- **Expense & Category Management with Ownership Isolation**
  - `GET /expenses/my`, `GET /expenses`, `GET /expenses/{id}`, `POST /expenses`, `PUT /expenses/{id}`, `DELETE /expenses/{id}`
  - `GET /expenses/summary?scope=my|all` — Aggregated totals, 6-month spending trend, and category breakdown for dashboard analytics.
  - `GET/POST/PUT/DELETE /categories` — User-scoped categories with duplicate-name and foreign-key protection.
  - Object-level authorization ensures standard users can only read, update, or delete their own expenses and categories.
- **Consistent Error Handling**
  - Structured JSON `ErrorResponse` for `400`, `401`, `403`, `404`, `409`, `429`, and `500` via `GlobalExceptionHandler`, `JwtAuthenticationEntryPoint`, and `CustomAccessDeniedHandler`.

---

## Architecture Overview

```text
com.expensetracker
├── auth/        # AuthController, AuthenticationServiceImpl, LoginAttemptService, DTOs
├── config/      # SecurityConfig, ApplicationConfig, CorsConfig, DataInitializer
├── security/    # JwtFilter, JwtService, CustomUserDetails, CustomUserDetailsService, TokenDenylistService
├── expense/     # Expense & Category entities, repositories, services, controllers, summary DTOs
├── controller/  # UserController, RoleController, ResourceController, ActionController, PermissionController
├── service/     # Admin user, role, resource, and action services
├── entity/      # User, Role, Resource, Action, ResourceAction
├── mapper/      # MapStruct mappers
└── exception/   # Typed exceptions & GlobalExceptionHandler
```

---

## Seeded Demo Accounts (`DataInitializer`)

| Role | Email | Password |
|---|---|---|
| `ROLE_ADMIN` | `admin@expensetracker.com` | `admin123` |
| `ROLE_USER` | `user@expensetracker.com` | `User@1234` |

Sample categories and expenses across the last 6 months are also seeded on an empty database for immediate dashboard visualization.

---

## Running Locally

### Prerequisites
- Java 21+
- MySQL 8+ (or configure `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`)

### Environment Variables (optional in `default` profile, required for `prod`)
- `DB_URL` (default: `jdbc:mysql://localhost:3306/expense_tracker1?createDatabaseIfNotExist=true`)
- `DB_USERNAME` (default: `root`)
- `DB_PASSWORD` (default: `root`)
- `JWT_SECRET` (must be at least 32 bytes; required when running with `--spring.profiles.active=prod`)
- `CORS_ALLOWED_ORIGINS` (default: `http://localhost:3000,http://localhost:5173,http://localhost:4200`)

### Run the API
```bash
./mvnw spring-boot:run
```
API starts on `http://localhost:8080`.

### Run Tests (uses H2 in-memory DB via `src/test/resources/application.yaml`)
```bash
./mvnw test
```
