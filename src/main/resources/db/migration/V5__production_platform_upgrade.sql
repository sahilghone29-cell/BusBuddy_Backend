-- BusBuddy V5: Production Booking, Merchant Payments, Operators, Coupons, Reviews, Refunds & Saved Passengers

-- 1. User email/OTP verification extensions
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS verification_otp VARCHAR(12),
    ADD COLUMN IF NOT EXISTS verification_otp_expiry TIMESTAMPTZ;

UPDATE users SET email_verified = TRUE WHERE is_demo = TRUE;

-- 2. Customer profile preferences
ALTER TABLE customers
    ADD COLUMN IF NOT EXISTS date_of_birth DATE,
    ADD COLUMN IF NOT EXISTS preferred_language VARCHAR(10) NOT NULL DEFAULT 'en';

-- 3. Travel Operator rich profile & verification governance
ALTER TABLE transit_operators
    ADD COLUMN IF NOT EXISTS logo_url TEXT,
    ADD COLUMN IF NOT EXISTS registration_number VARCHAR(80),
    ADD COLUMN IF NOT EXISTS contact_email VARCHAR(160),
    ADD COLUMN IF NOT EXISTS contact_phone VARCHAR(30),
    ADD COLUMN IF NOT EXISTS office_address TEXT,
    ADD COLUMN IF NOT EXISTS cancellation_policy TEXT,
    ADD COLUMN IF NOT EXISTS verification_status VARCHAR(25) NOT NULL DEFAULT 'UNVERIFIED';

UPDATE transit_operators
SET verification_status = CASE WHEN is_verified = TRUE THEN 'VERIFIED' ELSE 'UNVERIFIED' END;

-- 4. Saved Passengers per user account
CREATE TABLE IF NOT EXISTS saved_passengers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    full_name VARCHAR(120) NOT NULL,
    age INT NOT NULL CHECK (age >= 1 AND age <= 120),
    gender VARCHAR(15) NOT NULL CHECK (gender IN ('MALE', 'FEMALE', 'OTHER')),
    phone VARCHAR(20) NOT NULL,
    email VARCHAR(160) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_saved_passengers_user ON saved_passengers(user_id);

-- 5. Promo Coupons
CREATE TABLE IF NOT EXISTS coupons (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(40) NOT NULL UNIQUE,
    title VARCHAR(120) NOT NULL,
    description TEXT,
    discount_percent INT NOT NULL CHECK (discount_percent > 0 AND discount_percent <= 90),
    max_discount NUMERIC(10, 2) NOT NULL CHECK (max_discount >= 0),
    min_order_amount NUMERIC(10, 2) NOT NULL DEFAULT 0.00 CHECK (min_order_amount >= 0),
    valid_from TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    valid_until TIMESTAMPTZ NOT NULL DEFAULT (NOW() + INTERVAL '365 days'),
    usage_limit INT NOT NULL DEFAULT 1000 CHECK (usage_limit > 0),
    used_count INT NOT NULL DEFAULT 0 CHECK (used_count >= 0),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO coupons (code, title, description, discount_percent, max_discount, min_order_amount, usage_limit, active)
VALUES
    ('SAFAR10', 'Save 10% on Intercity Bus Bookings', 'Instant 10% savings up to Rs. 150 on bookings above Rs. 400.', 10, 150.00, 400.00, 5000, TRUE),
    ('FIRSTTRIP', 'Welcome Savings 15% Off', 'Enjoy 15% off up to Rs. 120 on your BusBuddy ticket.', 15, 120.00, 300.00, 5000, TRUE)
ON CONFLICT (code) DO NOTHING;

-- 6. Coupons & pending verification columns on bookings/payments
ALTER TABLE bookings
    ADD COLUMN IF NOT EXISTS coupon_code VARCHAR(40),
    ADD COLUMN IF NOT EXISTS discount_amount NUMERIC(10, 2) NOT NULL DEFAULT 0.00;

ALTER TABLE payments
    ADD COLUMN IF NOT EXISTS gateway_order_id VARCHAR(120),
    ADD COLUMN IF NOT EXISTS gateway_payment_id VARCHAR(120),
    ADD COLUMN IF NOT EXISTS utr_reference VARCHAR(120),
    ADD COLUMN IF NOT EXISTS payment_method_detail VARCHAR(60);

-- Safely widen check constraints on bookings, payments, notifications
DO $$
DECLARE
    c_name TEXT;
BEGIN
    SELECT conname INTO c_name FROM pg_constraint
    WHERE conrelid = 'bookings'::regclass AND contype = 'c' AND pg_get_constraintdef(oid) LIKE '%booking_status%';
    IF c_name IS NOT NULL THEN
        EXECUTE format('ALTER TABLE bookings DROP CONSTRAINT %I', c_name);
    END IF;
    ALTER TABLE bookings ADD CONSTRAINT chk_bookings_status
        CHECK (booking_status IN ('PENDING', 'PENDING_VERIFICATION', 'CONFIRMED', 'CANCELLED', 'COMPLETED'));

    SELECT conname INTO c_name FROM pg_constraint
    WHERE conrelid = 'payments'::regclass AND contype = 'c' AND pg_get_constraintdef(oid) LIKE '%payment_mode%';
    IF c_name IS NOT NULL THEN
        EXECUTE format('ALTER TABLE payments DROP CONSTRAINT %I', c_name);
    END IF;
    ALTER TABLE payments ADD CONSTRAINT chk_payments_mode
        CHECK (payment_mode IN ('DEMO_CARD', 'DEMO_UPI', 'DEMO_NETBANKING', 'CASH_COUNTER', 'RAZORPAY_SANDBOX', 'RAZORPAY', 'MANUAL_UPI'));

    SELECT conname INTO c_name FROM pg_constraint
    WHERE conrelid = 'payments'::regclass AND contype = 'c' AND pg_get_constraintdef(oid) LIKE '%payment_status%';
    IF c_name IS NOT NULL THEN
        EXECUTE format('ALTER TABLE payments DROP CONSTRAINT %I', c_name);
    END IF;
    ALTER TABLE payments ADD CONSTRAINT chk_payments_status
        CHECK (payment_status IN ('PENDING', 'PENDING_VERIFICATION', 'SUCCESS', 'FAILED', 'REFUNDED'));

    SELECT conname INTO c_name FROM pg_constraint
    WHERE conrelid = 'notifications'::regclass AND contype = 'c' AND pg_get_constraintdef(oid) LIKE '%channel%';
    IF c_name IS NOT NULL THEN
        EXECUTE format('ALTER TABLE notifications DROP CONSTRAINT %I', c_name);
    END IF;
    ALTER TABLE notifications ADD CONSTRAINT chk_notifications_channel
        CHECK (channel IN ('IN_APP', 'EMAIL', 'EMAIL_DEMO', 'SMS_DEMO'));
END $$;

-- 7. Refunds workflow table
CREATE TABLE IF NOT EXISTS refunds (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id UUID NOT NULL REFERENCES bookings(id) ON DELETE CASCADE,
    payment_id UUID REFERENCES payments(id) ON DELETE SET NULL,
    amount NUMERIC(10, 2) NOT NULL CHECK (amount >= 0),
    reason VARCHAR(255) NOT NULL,
    status VARCHAR(25) NOT NULL DEFAULT 'REQUESTED' CHECK (status IN ('REQUESTED', 'APPROVED', 'PROCESSED', 'REJECTED')),
    gateway_refund_id VARCHAR(120),
    processed_by VARCHAR(160),
    processed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_refunds_booking ON refunds(booking_id);
CREATE INDEX IF NOT EXISTS idx_refunds_status ON refunds(status);

-- 8. Verified Booking Reviews table
CREATE TABLE IF NOT EXISTS reviews (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id UUID NOT NULL UNIQUE REFERENCES bookings(id) ON DELETE CASCADE,
    trip_id UUID NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    operator_name VARCHAR(160) NOT NULL,
    reviewer_name VARCHAR(120) NOT NULL,
    rating INT NOT NULL CHECK (rating >= 1 AND rating <= 5),
    comment TEXT NOT NULL,
    verified_booking BOOLEAN NOT NULL DEFAULT TRUE,
    status VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED' CHECK (status IN ('PUBLISHED', 'HIDDEN')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_reviews_operator ON reviews(LOWER(operator_name));
CREATE INDEX IF NOT EXISTS idx_reviews_status ON reviews(status);
