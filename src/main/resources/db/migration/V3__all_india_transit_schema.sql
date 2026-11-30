-- BusBuddy V3: Real All-India Transit Schema Extensions
-- Backward-compatible with existing V1/V2 schema & Railway/Supabase deployments.

CREATE TABLE IF NOT EXISTS indian_cities (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    city_name VARCHAR(100) NOT NULL,
    state_name VARCHAR(100) NOT NULL,
    city_slug VARCHAR(100) NOT NULL UNIQUE,
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    is_major_hub BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_indian_cities_name ON indian_cities(LOWER(city_name));
CREATE INDEX IF NOT EXISTS idx_indian_cities_state ON indian_cities(LOWER(state_name));

CREATE TABLE IF NOT EXISTS transit_operators (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    operator_code VARCHAR(40) NOT NULL UNIQUE,
    operator_name VARCHAR(160) NOT NULL,
    operator_category VARCHAR(30) NOT NULL CHECK (operator_category IN ('GOVT_RTC', 'PRIVATE', 'CITY_BUS', 'DEMO')),
    state_name VARCHAR(100),
    website_url VARCHAR(255),
    data_source VARCHAR(50) NOT NULL DEFAULT 'INDIA_GTFS',
    license_note VARCHAR(255),
    is_verified BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS external_search_cache (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    source_city VARCHAR(100) NOT NULL,
    destination_city VARCHAR(100) NOT NULL,
    travel_date VARCHAR(20) NOT NULL,
    provider VARCHAR(40) NOT NULL,
    payload_json TEXT NOT NULL,
    read_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_ext_cache_route_date
    ON external_search_cache (LOWER(source_city), LOWER(destination_city), travel_date, provider);

-- Extend buses, routes, trips with data provenance & fare verification metadata
ALTER TABLE buses
    ADD COLUMN IF NOT EXISTS data_source VARCHAR(40) NOT NULL DEFAULT 'DEMO',
    ADD COLUMN IF NOT EXISTS operator_category VARCHAR(30) NOT NULL DEFAULT 'DEMO',
    ADD COLUMN IF NOT EXISTS state_name VARCHAR(100),
    ADD COLUMN IF NOT EXISTS source_attribution VARCHAR(255);

ALTER TABLE routes
    ADD COLUMN IF NOT EXISTS data_source VARCHAR(40) NOT NULL DEFAULT 'DEMO',
    ADD COLUMN IF NOT EXISTS state_name VARCHAR(100),
    ADD COLUMN IF NOT EXISTS source_attribution VARCHAR(255);

ALTER TABLE trips
    ADD COLUMN IF NOT EXISTS data_source VARCHAR(40) NOT NULL DEFAULT 'DEMO',
    ADD COLUMN IF NOT EXISTS source_type VARCHAR(30) NOT NULL DEFAULT 'BOOKABLE_DEMO',
    ADD COLUMN IF NOT EXISTS fare_status VARCHAR(25) NOT NULL DEFAULT 'DEMO',
    ADD COLUMN IF NOT EXISTS external_booking_url TEXT,
    ADD COLUMN IF NOT EXISTS source_attribution VARCHAR(255),
    ADD COLUMN IF NOT EXISTS last_synced_at TIMESTAMPTZ;
