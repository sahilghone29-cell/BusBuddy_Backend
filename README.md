# BusBuddy Backend (Java 21 + Spring Boot + PostgreSQL)

Commercial-style Travel & Bus Business Management System REST API.

## Architecture
`Angular Frontend -> Spring Boot REST API (JWT + Spring Security + JPA) -> Supabase PostgreSQL`

## Tech Stack
- Java 21, Spring Boot 3.4.3
- Spring Web, Spring Data JPA, Hibernate
- Spring Security + JWT (`jjwt 0.12.6`) + BCrypt Password Hashing
- Bean Validation (`jakarta.validation`)
- Flyway Database Migrations (`V1__init_schema.sql`, `V2__seed_demo_data.sql`)
- Springdoc OpenAPI / Swagger UI (`/swagger-ui.html`)
- Spring Boot Actuator (`/actuator/health`)
- JUnit 5, Mockito, H2 (test profile)

## Folder Structure
```text
busbuddy-backend/
├── src/main/java/com/busbuddy/
│   ├── config/        # OpenAPI configuration
│   ├── controller/    # REST controllers (Auth, Buses, Routes, Trips, Bookings, Payments, Admin, Staff)
│   ├── dto/           # Validated request/response records
│   ├── entity/        # 13 JPA entities
│   ├── exception/     # GlobalExceptionHandler & custom exceptions
│   ├── mapper/        # Entity-to-DTO mappers
│   ├── repository/    # Spring Data JPA repositories with pessimistic locking
│   ├── security/      # JWT filter, JwtService, SecurityConfig
│   └── service/       # Business logic, transactional booking, reporting
├── src/main/resources/
│   ├── db/migration/  # Flyway V1 schema & V2 Indian demo dataset
│   ├── application.yml
│   └── application-prod.yml
├── supabase/          # Supabase setup guide
├── Dockerfile
└── render.yaml
```

## Environment Variables
See `.env.example`:
- `DB_URL` (Supabase JDBC URL)
- `DB_USERNAME`
- `DB_PASSWORD`
- `JWT_SECRET`
- `CORS_ALLOWED_ORIGINS`
- `PAYMENT_MODE` (`DEMO` or `RAZORPAY_SANDBOX`)

## Local Run & Test
```bash
mvn test
DB_URL=jdbc:postgresql://localhost:5432/busbuddy DB_USERNAME=postgres DB_PASSWORD=postgres mvn spring-boot:run
```
Swagger UI: `http://localhost:8080/swagger-ui.html`
Health Check: `http://localhost:8080/actuator/health`

## Deployment (Render)
1. Push `busbuddy-backend` to GitHub (`busbuddy-backend` repo).
2. Create a Web Service on Render using `Dockerfile` / `render.yaml`.
3. Configure `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, and `CORS_ALLOWED_ORIGINS`.
4. Verify `/actuator/health` returns `{"status":"UP"}`.
