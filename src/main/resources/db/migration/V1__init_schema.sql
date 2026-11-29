-- BusBuddy PostgreSQL Schema (Flyway V1)
-- Normalized relational schema for Travel & Bus Business Management System

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- 1. Roles
CREATE TABLE roles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(30) NOT NULL UNIQUE CHECK (name IN ('ADMIN', 'STAFF', 'CUSTOMER')),
    description VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 2. Users
CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(160) NOT NULL UNIQUE,
    phone VARCHAR(20) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role_id UUID NOT NULL REFERENCES roles(id),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'INACTIVE', 'SUSPENDED')),
    reset_token VARCHAR(120),
    reset_token_expiry TIMESTAMPTZ,
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_users_email ON users(email);
CREATE INDEX idx_users_role_id ON users(role_id);

-- 3. Customers
CREATE TABLE customers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID UNIQUE REFERENCES users(id) ON DELETE SET NULL,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(160) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    age INT CHECK (age IS NULL OR (age >= 1 AND age <= 120)),
    gender VARCHAR(15) CHECK (gender IS NULL OR gender IN ('MALE', 'FEMALE', 'OTHER')),
    city VARCHAR(80),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'INACTIVE')),
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_customers_email ON customers(email);
CREATE INDEX idx_customers_phone ON customers(phone);
CREATE INDEX idx_customers_status ON customers(status);

-- 4. Buses
CREATE TABLE buses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    bus_code VARCHAR(30) NOT NULL UNIQUE,
    registration_number VARCHAR(30) NOT NULL UNIQUE,
    operator_name VARCHAR(120) NOT NULL,
    bus_name VARCHAR(120) NOT NULL,
    bus_type VARCHAR(40) NOT NULL,
    ac_type VARCHAR(15) NOT NULL CHECK (ac_type IN ('AC', 'NON_AC')),
    seat_layout_type VARCHAR(25) NOT NULL CHECK (seat_layout_type IN ('SLEEPER', 'SEATER', 'SEATER_SLEEPER')),
    seating_capacity INT NOT NULL CHECK (seating_capacity > 0 AND seating_capacity <= 80),
    amenities TEXT NOT NULL DEFAULT '',
    operational_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (operational_status IN ('ACTIVE', 'MAINTENANCE', 'INACTIVE')),
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_buses_status ON buses(operational_status);
CREATE INDEX idx_buses_operator ON buses(operator_name);

-- 5. Routes
CREATE TABLE routes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    route_code VARCHAR(30) NOT NULL UNIQUE,
    source_city VARCHAR(80) NOT NULL,
    destination_city VARCHAR(80) NOT NULL,
    source_lat DOUBLE PRECISION NOT NULL,
    source_lng DOUBLE PRECISION NOT NULL,
    dest_lat DOUBLE PRECISION NOT NULL,
    dest_lng DOUBLE PRECISION NOT NULL,
    distance_km INT NOT NULL CHECK (distance_km > 0),
    estimated_duration_minutes INT NOT NULL CHECK (estimated_duration_minutes > 0),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'INACTIVE')),
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (LOWER(source_city) <> LOWER(destination_city))
);

CREATE INDEX idx_routes_cities ON routes(LOWER(source_city), LOWER(destination_city));
CREATE INDEX idx_routes_status ON routes(status);

-- 6. Route Stops
CREATE TABLE route_stops (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    route_id UUID NOT NULL REFERENCES routes(id) ON DELETE CASCADE,
    stop_order INT NOT NULL CHECK (stop_order > 0),
    stop_name VARCHAR(120) NOT NULL,
    city_name VARCHAR(80) NOT NULL,
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    arrival_offset_minutes INT NOT NULL DEFAULT 0 CHECK (arrival_offset_minutes >= 0),
    is_boarding_point BOOLEAN NOT NULL DEFAULT TRUE,
    is_dropping_point BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (route_id, stop_order)
);

CREATE INDEX idx_route_stops_route_id ON route_stops(route_id);

-- 7. Trips
CREATE TABLE trips (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    trip_code VARCHAR(35) NOT NULL UNIQUE,
    bus_id UUID NOT NULL REFERENCES buses(id),
    route_id UUID NOT NULL REFERENCES routes(id),
    departure_time TIMESTAMPTZ NOT NULL,
    arrival_time TIMESTAMPTZ NOT NULL,
    boarding_points TEXT NOT NULL,
    dropping_points TEXT NOT NULL,
    fare NUMERIC(10, 2) NOT NULL CHECK (fare >= 0),
    total_seats INT NOT NULL CHECK (total_seats > 0),
    available_seats INT NOT NULL CHECK (available_seats >= 0),
    trip_status VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED' CHECK (trip_status IN ('SCHEDULED', 'BOARDING', 'DEPARTED', 'COMPLETED', 'CANCELLED')),
    version BIGINT NOT NULL DEFAULT 0,
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (arrival_time > departure_time),
    CHECK (available_seats <= total_seats)
);

CREATE INDEX idx_trips_bus_time ON trips(bus_id, departure_time, arrival_time);
CREATE INDEX idx_trips_route_id ON trips(route_id);
CREATE INDEX idx_trips_departure ON trips(departure_time);
CREATE INDEX idx_trips_status ON trips(trip_status);

-- 8. Seats (generated per trip)
CREATE TABLE seats (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    trip_id UUID NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
    seat_number VARCHAR(10) NOT NULL,
    seat_type VARCHAR(25) NOT NULL CHECK (seat_type IN ('SEATER', 'SLEEPER_LOWER', 'SLEEPER_UPPER')),
    deck VARCHAR(10) NOT NULL DEFAULT 'LOWER' CHECK (deck IN ('LOWER', 'UPPER')),
    row_no INT NOT NULL CHECK (row_no > 0),
    col_no INT NOT NULL CHECK (col_no > 0),
    is_window BOOLEAN NOT NULL DEFAULT FALSE,
    fare NUMERIC(10, 2) NOT NULL CHECK (fare >= 0),
    status VARCHAR(15) NOT NULL DEFAULT 'AVAILABLE' CHECK (status IN ('AVAILABLE', 'BOOKED', 'LOCKED')),
    UNIQUE (trip_id, seat_number)
);

CREATE INDEX idx_seats_trip_status ON seats(trip_id, status);

-- 9. Bookings
CREATE TABLE bookings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    pnr VARCHAR(20) NOT NULL UNIQUE,
    customer_id UUID NOT NULL REFERENCES customers(id),
    trip_id UUID NOT NULL REFERENCES trips(id),
    booked_by_user_id UUID REFERENCES users(id),
    booking_date TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    passenger_count INT NOT NULL CHECK (passenger_count > 0),
    base_fare NUMERIC(10, 2) NOT NULL CHECK (base_fare >= 0),
    tax_amount NUMERIC(10, 2) NOT NULL CHECK (tax_amount >= 0),
    total_amount NUMERIC(10, 2) NOT NULL CHECK (total_amount >= 0),
    booking_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (booking_status IN ('PENDING', 'CONFIRMED', 'CANCELLED', 'COMPLETED')),
    boarding_point VARCHAR(150) NOT NULL,
    dropping_point VARCHAR(150) NOT NULL,
    cancellation_reason VARCHAR(255),
    cancelled_at TIMESTAMPTZ,
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_bookings_pnr ON bookings(pnr);
CREATE INDEX idx_bookings_customer_id ON bookings(customer_id);
CREATE INDEX idx_bookings_trip_id ON bookings(trip_id);
CREATE INDEX idx_bookings_status ON bookings(booking_status);
CREATE INDEX idx_bookings_date ON bookings(booking_date);

-- 10. Booking Passengers (enforces no duplicate active seat per trip at DB level)
CREATE TABLE booking_passengers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id UUID NOT NULL REFERENCES bookings(id) ON DELETE CASCADE,
    trip_id UUID NOT NULL REFERENCES trips(id),
    seat_id UUID NOT NULL REFERENCES seats(id),
    seat_number VARCHAR(10) NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    age INT NOT NULL CHECK (age >= 1 AND age <= 120),
    gender VARCHAR(15) NOT NULL CHECK (gender IN ('MALE', 'FEMALE', 'OTHER')),
    phone VARCHAR(20) NOT NULL,
    email VARCHAR(160) NOT NULL,
    seat_fare NUMERIC(10, 2) NOT NULL CHECK (seat_fare >= 0),
    is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE UNIQUE INDEX uq_active_trip_seat ON booking_passengers(trip_id, seat_id) WHERE is_active = TRUE;
CREATE INDEX idx_booking_passengers_booking_id ON booking_passengers(booking_id);

-- 11. Payments
CREATE TABLE payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id UUID NOT NULL REFERENCES bookings(id) ON DELETE CASCADE,
    transaction_ref VARCHAR(64) NOT NULL UNIQUE,
    payment_mode VARCHAR(30) NOT NULL CHECK (payment_mode IN ('DEMO_CARD', 'DEMO_UPI', 'DEMO_NETBANKING', 'CASH_COUNTER', 'RAZORPAY_SANDBOX')),
    amount NUMERIC(10, 2) NOT NULL CHECK (amount >= 0),
    currency VARCHAR(10) NOT NULL DEFAULT 'INR',
    payment_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (payment_status IN ('PENDING', 'SUCCESS', 'FAILED', 'REFUNDED')),
    is_demo BOOLEAN NOT NULL DEFAULT TRUE,
    gateway_signature VARCHAR(255),
    paid_at TIMESTAMPTZ,
    refunded_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_payments_booking_id ON payments(booking_id);
CREATE INDEX idx_payments_status ON payments(payment_status);

-- 12. Notifications
CREATE TABLE notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID REFERENCES users(id) ON DELETE CASCADE,
    booking_id UUID REFERENCES bookings(id) ON DELETE CASCADE,
    channel VARCHAR(20) NOT NULL CHECK (channel IN ('IN_APP', 'EMAIL_DEMO', 'SMS_DEMO')),
    title VARCHAR(160) NOT NULL,
    message TEXT NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_notifications_user_id ON notifications(user_id);

-- 13. Audit Logs
CREATE TABLE audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    actor_email VARCHAR(160),
    actor_role VARCHAR(30),
    action VARCHAR(100) NOT NULL,
    entity_type VARCHAR(50) NOT NULL,
    entity_id VARCHAR(100),
    details TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_audit_logs_created_at ON audit_logs(created_at DESC);
CREATE INDEX idx_audit_logs_entity ON audit_logs(entity_type, entity_id);
