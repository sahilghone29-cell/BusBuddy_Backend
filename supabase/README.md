# Supabase PostgreSQL Setup Guide for BusBuddy

BusBuddy uses **Supabase PostgreSQL** as the database provider, accessed **exclusively by Spring Boot** via JDBC + Spring Data JPA + Flyway migrations. Angular never connects directly to Supabase or holds any database credentials.

## Option A: Automatic Migration via Flyway (Recommended)
1. Create a new project in [Supabase](https://supabase.com/).
2. Navigate to **Project Settings -> Database -> Connection string (JDBC)** (use the **Session pooler** host on port `5432` for IPv4 compatibility with Render/local dev, or Direct connection if IPv6 is available).
3. Set environment variables in `busbuddy-backend` (or Render dashboard):
   ```env
   SPRING_PROFILES_ACTIVE=prod
   DB_URL=jdbc:postgresql://aws-0-<region>.pooler.supabase.com:5432/postgres?sslmode=require
   DB_USERNAME=postgres.<project-ref>
   DB_PASSWORD=<your-database-password>
   JWT_SECRET=<64-char-random-secret>
   CORS_ALLOWED_ORIGINS=https://your-frontend.vercel.app,http://localhost:4200
   ```
4. Start Spring Boot: Flyway will automatically execute `V1__init_schema.sql` (13 normalized tables) and `V2__seed_demo_data.sql` (realistic Indian demo fleet, 15 corridors, 45 trips, 50 customers, 32 bookings).

## Option B: Manual Import via Supabase SQL Editor
If you prefer to initialize and inspect tables in Supabase SQL Editor before starting the backend:
1. Open **Supabase Dashboard -> SQL Editor -> New Query**.
2. Paste and run `src/main/resources/db/migration/V1__init_schema.sql`.
3. Paste and run `src/main/resources/db/migration/V2__seed_demo_data.sql`.
4. Note: When Spring Boot starts with `spring.flyway.baseline-on-migrate=true`, Flyway safely baselines the existing tables.

## Demo Login Credentials (Clearly Labelled Demo Data)
- **Admin:** `admin@busbuddy.demo` / `Admin@123`
- **Staff:** `staff@busbuddy.demo` / `Staff@123`
- **Customer:** `sahil@busbuddy.demo` / `Customer@123`
