-- BusBuddy Demo Dataset Seed Migration (Flyway V2)
-- Clearly labelled DEMO records using realistic Indian cities and demo operators.
-- Do NOT represent demo operators or schedules as live commercial data.

DO $$
DECLARE
    v_role_admin UUID;
    v_role_staff UUID;
    v_role_cust UUID;
    v_admin_id UUID;
    v_staff_id UUID;
    v_cust_user_id UUID;
    v_bus_ids UUID[];
    v_route_ids UUID[];
    v_trip_ids UUID[];
    v_cust_ids UUID[];
    v_trip_id UUID;
    v_bus_id UUID;
    v_route_id UUID;
    v_cap INT;
    v_layout VARCHAR(25);
    v_fare NUMERIC(10,2);
    v_dep TIMESTAMPTZ;
    v_dur INT;
    v_b_pts TEXT;
    v_d_pts TEXT;
    v_seat_id UUID;
    v_seat_no VARCHAR(10);
    v_seat_fare NUMERIC(10,2);
    v_booking_id UUID;
    v_pnr VARCHAR(20);
    v_status VARCHAR(20);
    v_bdate TIMESTAMPTZ;
    i INT;
    j INT;
    k INT;
    v_cities TEXT[] := ARRAY['Mumbai','Pune','Nashik','Nagpur','Thane','Goa','Kolhapur','Bengaluru','Hyderabad','Ahmedabad','Surat','Indore','Delhi'];
BEGIN
    -- 1. Roles
    INSERT INTO roles (id, name, description) VALUES
        (gen_random_uuid(), 'ADMIN', 'Travel business owner / full administrator'),
        (gen_random_uuid(), 'STAFF', 'Counter and operations staff'),
        (gen_random_uuid(), 'CUSTOMER', 'Registered bus booking customer');

    SELECT id INTO v_role_admin FROM roles WHERE name = 'ADMIN';
    SELECT id INTO v_role_staff FROM roles WHERE name = 'STAFF';
    SELECT id INTO v_role_cust  FROM roles WHERE name = 'CUSTOMER';

    -- 2. Demo Users (BCrypt via pgcrypto)
    INSERT INTO users (id, full_name, email, phone, password_hash, role_id, status, is_demo) VALUES
        (gen_random_uuid(), 'Sahil Ganesh Ghone (Demo Admin)', 'admin@busbuddy.demo', '+919820010001', crypt('Admin@123', gen_salt('bf', 10)), v_role_admin, 'ACTIVE', TRUE),
        (gen_random_uuid(), 'Rohan Kulkarni (Demo Staff)', 'staff@busbuddy.demo', '+919820010002', crypt('Staff@123', gen_salt('bf', 10)), v_role_staff, 'ACTIVE', TRUE),
        (gen_random_uuid(), 'Aarav Deshmukh (Demo Customer)', 'sahil@busbuddy.demo', '+919820010003', crypt('Customer@123', gen_salt('bf', 10)), v_role_cust, 'ACTIVE', TRUE),
        (gen_random_uuid(), 'Priya Sharma (Demo Customer)', 'priya@busbuddy.demo', '+919820010004', crypt('Customer@123', gen_salt('bf', 10)), v_role_cust, 'ACTIVE', TRUE),
        (gen_random_uuid(), 'Vikram Joshi (Demo Customer)', 'vikram@busbuddy.demo', '+919820010005', crypt('Customer@123', gen_salt('bf', 10)), v_role_cust, 'ACTIVE', TRUE);

    SELECT id INTO v_admin_id FROM users WHERE email = 'admin@busbuddy.demo';
    SELECT id INTO v_staff_id FROM users WHERE email = 'staff@busbuddy.demo';
    SELECT id INTO v_cust_user_id FROM users WHERE email = 'sahil@busbuddy.demo';

    -- 3. 20 Demo Buses
    INSERT INTO buses (bus_code, registration_number, operator_name, bus_name, bus_type, ac_type, seat_layout_type, seating_capacity, amenities, operational_status, is_demo) VALUES
        ('BB-BUS-001', 'MH-01-BB-1001', 'Sahyadri Express (Demo)', 'Sahyadri Volvo 9600', 'Volvo Multi-Axle AC Sleeper', 'AC', 'SLEEPER', 30, 'WiFi,USB Charging,Blanket,Water Bottle,Reading Light', 'ACTIVE', TRUE),
        ('BB-BUS-002', 'MH-12-BB-1002', 'Deccan Cruiser (Demo)', 'Deccan Shivneri Gold', 'AC Seater Executive', 'AC', 'SEATER', 40, 'WiFi,USB Charging,Water Bottle,CCTV', 'ACTIVE', TRUE),
        ('BB-BUS-003', 'MH-04-BB-1003', 'Konkan Voyager (Demo)', 'Konkan Coastal Sleeper', 'AC Sleeper 2+1', 'AC', 'SLEEPER', 30, 'USB Charging,Blanket,Pillow,Emergency Exit', 'ACTIVE', TRUE),
        ('BB-BUS-004', 'MH-15-BB-1004', 'Godavari Coach (Demo)', 'Godavari Express', 'Non-AC Seater 2+2', 'NON_AC', 'SEATER', 44, 'First Aid,Water Bottle,Luggage Rack', 'ACTIVE', TRUE),
        ('BB-BUS-005', 'MH-31-BB-1005', 'Vidarbha Line (Demo)', 'Orange City Sleeper', 'AC Sleeper 2+1', 'AC', 'SLEEPER', 30, 'WiFi,Charging Port,Blanket,Reading Light', 'ACTIVE', TRUE),
        ('BB-BUS-006', 'GA-01-BB-1006', 'Konkan Voyager (Demo)', 'Mandovi Night Rider', 'Volvo Multi-Axle AC Sleeper', 'AC', 'SLEEPER', 30, 'WiFi,USB Charging,Blanket,Snack Pack', 'ACTIVE', TRUE),
        ('BB-BUS-007', 'MH-09-BB-1007', 'Sahyadri Express (Demo)', 'Mahalaxmi Hybrid', 'AC Seater + Sleeper', 'AC', 'SEATER_SLEEPER', 36, 'USB Charging,Water Bottle,CCTV,Reading Light', 'ACTIVE', TRUE),
        ('BB-BUS-008', 'KA-01-BB-1008', 'Deccan Cruiser (Demo)', 'Silicon Valley Express', 'Scania Metrolink AC Sleeper', 'AC', 'SLEEPER', 30, 'WiFi,USB Charging,Blanket,Water Bottle', 'ACTIVE', TRUE),
        ('BB-BUS-009', 'TS-09-BB-1009', 'Deccan Cruiser (Demo)', 'Charminar Royal', 'Volvo Multi-Axle AC Sleeper', 'AC', 'SLEEPER', 30, 'WiFi,USB Charging,Blanket,Pillow', 'ACTIVE', TRUE),
        ('BB-BUS-010', 'GJ-01-BB-1010', 'Sabarmati Travels (Demo)', 'Sabarmati AC Coach', 'AC Seater Executive', 'AC', 'SEATER', 40, 'WiFi,USB Charging,Water Bottle', 'ACTIVE', TRUE),
        ('BB-BUS-011', 'GJ-05-BB-1011', 'Sabarmati Travels (Demo)', 'Tapi Highway Line', 'Non-AC Sleeper 2+1', 'NON_AC', 'SLEEPER', 30, 'Charging Port,Luggage Rack,First Aid', 'ACTIVE', TRUE),
        ('BB-BUS-012', 'MP-09-BB-1012', 'Malwa Coach (Demo)', 'Malwa Heritage', 'AC Seater + Sleeper', 'AC', 'SEATER_SLEEPER', 36, 'USB Charging,Blanket,Water Bottle', 'ACTIVE', TRUE),
        ('BB-BUS-013', 'DL-01-BB-1013', 'Indraprastha Line (Demo)', 'Yamuna Vista', 'Volvo Multi-Axle AC Sleeper', 'AC', 'SLEEPER', 30, 'WiFi,USB Charging,Blanket,Water Bottle,CCTV', 'ACTIVE', TRUE),
        ('BB-BUS-014', 'MH-02-BB-1014', 'Sahyadri Express (Demo)', 'Western Ghats Shuttle', 'AC Seater Executive', 'AC', 'SEATER', 40, 'USB Charging,Water Bottle,CCTV', 'ACTIVE', TRUE),
        ('BB-BUS-015', 'MH-14-BB-1015', 'Godavari Coach (Demo)', 'Pimpri Commuter', 'Non-AC Seater 2+2', 'NON_AC', 'SEATER', 44, 'First Aid,Luggage Rack', 'ACTIVE', TRUE),
        ('BB-BUS-016', 'MH-04-BB-1016', 'Konkan Voyager (Demo)', 'Sindhudurg Sleeper', 'Non-AC Sleeper 2+1', 'NON_AC', 'SLEEPER', 30, 'Reading Light,Water Bottle,First Aid', 'ACTIVE', TRUE),
        ('BB-BUS-017', 'KA-05-BB-1017', 'Deccan Cruiser (Demo)', 'Nandi Hills Liner', 'AC Seater Executive', 'AC', 'SEATER', 40, 'WiFi,USB Charging,Water Bottle', 'ACTIVE', TRUE),
        ('BB-BUS-018', 'GJ-01-BB-1018', 'Sabarmati Travels (Demo)', 'Girnar Express', 'AC Sleeper 2+1', 'AC', 'SLEEPER', 30, 'WiFi,Charging Port,Blanket', 'MAINTENANCE', TRUE),
        ('BB-BUS-019', 'MP-09-BB-1019', 'Malwa Coach (Demo)', 'Narmada Cruiser', 'Non-AC Seater 2+2', 'NON_AC', 'SEATER', 44, 'First Aid,Water Bottle', 'ACTIVE', TRUE),
        ('BB-BUS-020', 'DL-01-BB-1020', 'Indraprastha Line (Demo)', 'Aravalli Express', 'AC Seater + Sleeper', 'AC', 'SEATER_SLEEPER', 36, 'WiFi,USB Charging,Blanket', 'INACTIVE', TRUE);

    SELECT ARRAY(SELECT id FROM buses WHERE operational_status = 'ACTIVE' ORDER BY bus_code) INTO v_bus_ids;

    -- 4. 15 Demo Routes with realistic Indian city coordinates
    INSERT INTO routes (route_code, source_city, destination_city, source_lat, source_lng, dest_lat, dest_lng, distance_km, estimated_duration_minutes, status, is_demo) VALUES
        ('RT-MUM-PUN', 'Mumbai', 'Pune', 19.0760, 72.8777, 18.5204, 73.8567, 149, 210, 'ACTIVE', TRUE),
        ('RT-PUN-MUM', 'Pune', 'Mumbai', 18.5204, 73.8567, 19.0760, 72.8777, 149, 215, 'ACTIVE', TRUE),
        ('RT-MUM-GOA', 'Mumbai', 'Goa', 19.0760, 72.8777, 15.4909, 73.8278, 585, 660, 'ACTIVE', TRUE),
        ('RT-MUM-NSK', 'Mumbai', 'Nashik', 19.0760, 72.8777, 19.9975, 73.7898, 167, 240, 'ACTIVE', TRUE),
        ('RT-PUN-NAG', 'Pune', 'Nagpur', 18.5204, 73.8567, 21.1458, 79.0882, 710, 780, 'ACTIVE', TRUE),
        ('RT-THN-KOP', 'Thane', 'Kolhapur', 19.2183, 72.9781, 16.7050, 74.2433, 385, 450, 'ACTIVE', TRUE),
        ('RT-PUN-BLR', 'Pune', 'Bengaluru', 18.5204, 73.8567, 12.9716, 77.5946, 840, 840, 'ACTIVE', TRUE),
        ('RT-MUM-AMD', 'Mumbai', 'Ahmedabad', 19.0760, 72.8777, 23.0225, 72.5714, 525, 570, 'ACTIVE', TRUE),
        ('RT-AMD-SRT', 'Ahmedabad', 'Surat', 23.0225, 72.5714, 21.1702, 72.8311, 265, 300, 'ACTIVE', TRUE),
        ('RT-PUN-HYD', 'Pune', 'Hyderabad', 18.5204, 73.8567, 17.3850, 78.4867, 560, 600, 'ACTIVE', TRUE),
        ('RT-BLR-HYD', 'Bengaluru', 'Hyderabad', 12.9716, 77.5946, 17.3850, 78.4867, 570, 570, 'ACTIVE', TRUE),
        ('RT-IND-MUM', 'Indore', 'Mumbai', 22.7196, 75.8577, 19.0760, 72.8777, 585, 660, 'ACTIVE', TRUE),
        ('RT-DEL-IND', 'Delhi', 'Indore', 28.6139, 77.2090, 22.7196, 75.8577, 810, 840, 'ACTIVE', TRUE),
        ('RT-NSK-NAG', 'Nashik', 'Nagpur', 19.9975, 73.7898, 21.1458, 79.0882, 680, 720, 'ACTIVE', TRUE),
        ('RT-GOA-BLR', 'Goa', 'Bengaluru', 15.4909, 73.8278, 12.9716, 77.5946, 560, 630, 'ACTIVE', TRUE);

    -- Route Stops for key corridors (for interactive Leaflet route map)
    FOR v_route_id IN SELECT id FROM routes LOOP
        INSERT INTO route_stops (route_id, stop_order, stop_name, city_name, latitude, longitude, arrival_offset_minutes, is_boarding_point, is_dropping_point)
        SELECT id, 1, source_city || ' Central Terminal (Demo)', source_city, source_lat, source_lng, 0, TRUE, FALSE FROM routes WHERE id = v_route_id;

        INSERT INTO route_stops (route_id, stop_order, stop_name, city_name, latitude, longitude, arrival_offset_minutes, is_boarding_point, is_dropping_point)
        SELECT id, 2, source_city || ' Highway Junction (Demo)', source_city || ' Outskirts', (source_lat + dest_lat)/2.0, (source_lng + dest_lng)/2.0, estimated_duration_minutes / 2, TRUE, TRUE FROM routes WHERE id = v_route_id;

        INSERT INTO route_stops (route_id, stop_order, stop_name, city_name, latitude, longitude, arrival_offset_minutes, is_boarding_point, is_dropping_point)
        SELECT id, 3, destination_city || ' Bus Hub (Demo)', destination_city, dest_lat, dest_lng, estimated_duration_minutes, FALSE, TRUE FROM routes WHERE id = v_route_id;
    END LOOP;

    SELECT ARRAY(SELECT id FROM routes ORDER BY route_code) INTO v_route_ids;

    -- 5. 45+ Scheduled Demo Trips (36 upcoming across days 0..8, plus 9 completed historical trips across past 4 months)
    FOR i IN 1..45 LOOP
        v_bus_id := v_bus_ids[((i - 1) % array_length(v_bus_ids, 1)) + 1];
        v_route_id := v_route_ids[((i - 1) % array_length(v_route_ids, 1)) + 1];
        SELECT seating_capacity, seat_layout_type INTO v_cap, v_layout FROM buses WHERE id = v_bus_id;
        SELECT estimated_duration_minutes, source_city, destination_city INTO v_dur, v_b_pts, v_d_pts FROM routes WHERE id = v_route_id;

        IF i <= 36 THEN
            -- Spread non-overlapping trips for each bus across different days/slots
            v_dep := date_trunc('day', NOW() AT TIME ZONE 'Asia/Kolkata') AT TIME ZONE 'Asia/Kolkata'
                     + (((i - 1) / 6)::INT || ' days')::INTERVAL
                     + (((6 + ((i * 3) % 16)))::INT || ' hours')::INTERVAL;
            v_status := 'SCHEDULED';
        ELSE
            -- Historical trips spread across past 4 months for Dashboard trends & Monthly Revenue charts
            v_dep := NOW() - ((((i - 36) * 14)) || ' days')::INTERVAL;
            v_status := 'COMPLETED';
        END IF;

        v_fare := 450.00 + ((i % 9) * 150.00);
        v_trip_id := gen_random_uuid();

        INSERT INTO trips (id, trip_code, bus_id, route_id, departure_time, arrival_time, boarding_points, dropping_points, fare, total_seats, available_seats, trip_status, is_demo)
        VALUES (
            v_trip_id,
            'BB-TRP-' || LPAD(i::TEXT, 3, '0'),
            v_bus_id,
            v_route_id,
            v_dep,
            v_dep + (v_dur || ' minutes')::INTERVAL,
            v_b_pts || ' Central Terminal,' || v_b_pts || ' Express Gate',
            v_d_pts || ' Bus Hub,' || v_d_pts || ' City Center',
            v_fare,
            v_cap,
            v_cap,
            v_status,
            TRUE
        );

        -- Generate seats for each trip
        IF v_layout = 'SLEEPER' THEN
            FOR j IN 1..(v_cap / 2) LOOP
                INSERT INTO seats (trip_id, seat_number, seat_type, deck, row_no, col_no, is_window, fare, status)
                VALUES (v_trip_id, 'L' || j, 'SLEEPER_LOWER', 'LOWER', ((j - 1) / 3) + 1, ((j - 1) % 3) + 1, (((j - 1) % 3) IN (0, 2)), v_fare, 'AVAILABLE');
            END LOOP;
            FOR j IN 1..(v_cap - (v_cap / 2)) LOOP
                INSERT INTO seats (trip_id, seat_number, seat_type, deck, row_no, col_no, is_window, fare, status)
                VALUES (v_trip_id, 'U' || j, 'SLEEPER_UPPER', 'UPPER', ((j - 1) / 3) + 1, ((j - 1) % 3) + 1, (((j - 1) % 3) IN (0, 2)), v_fare + 100.00, 'AVAILABLE');
            END LOOP;
        ELSIF v_layout = 'SEATER_SLEEPER' THEN
            FOR j IN 1..ROUND(v_cap * 0.6)::INT LOOP
                INSERT INTO seats (trip_id, seat_number, seat_type, deck, row_no, col_no, is_window, fare, status)
                VALUES (v_trip_id, 'L' || j, 'SEATER', 'LOWER', ((j - 1) / 4) + 1, ((j - 1) % 4) + 1, (((j - 1) % 4) IN (0, 3)), v_fare, 'AVAILABLE');
            END LOOP;
            FOR j IN 1..(v_cap - ROUND(v_cap * 0.6)::INT) LOOP
                INSERT INTO seats (trip_id, seat_number, seat_type, deck, row_no, col_no, is_window, fare, status)
                VALUES (v_trip_id, 'U' || j, 'SLEEPER_UPPER', 'UPPER', ((j - 1) / 3) + 1, ((j - 1) % 3) + 1, (((j - 1) % 3) IN (0, 2)), v_fare + 150.00, 'AVAILABLE');
            END LOOP;
        ELSE
            FOR j IN 1..v_cap LOOP
                INSERT INTO seats (trip_id, seat_number, seat_type, deck, row_no, col_no, is_window, fare, status)
                VALUES (v_trip_id, 'L' || j, 'SEATER', 'LOWER', ((j - 1) / 4) + 1, ((j - 1) % 4) + 1, (((j - 1) % 4) IN (0, 3)), v_fare, 'AVAILABLE');
            END LOOP;
        END IF;
    END LOOP;

    SELECT ARRAY(SELECT id FROM trips ORDER BY trip_code) INTO v_trip_ids;

    -- 6. 50 Demo Customers (linking first 3 to demo customer user accounts)
    INSERT INTO customers (user_id, full_name, email, phone, age, gender, city, status, is_demo)
    SELECT id, full_name, email, phone, 24, 'MALE', 'Mumbai', 'ACTIVE', TRUE FROM users WHERE email = 'sahil@busbuddy.demo';

    INSERT INTO customers (user_id, full_name, email, phone, age, gender, city, status, is_demo)
    SELECT id, full_name, email, phone, 27, 'FEMALE', 'Pune', 'ACTIVE', TRUE FROM users WHERE email = 'priya@busbuddy.demo';

    INSERT INTO customers (user_id, full_name, email, phone, age, gender, city, status, is_demo)
    SELECT id, full_name, email, phone, 31, 'MALE', 'Nagpur', 'ACTIVE', TRUE FROM users WHERE email = 'vikram@busbuddy.demo';

    FOR i IN 4..50 LOOP
        INSERT INTO customers (full_name, email, phone, age, gender, city, status, is_demo)
        VALUES (
            'Demo Passenger ' || LPAD(i::TEXT, 2, '0'),
            'demo.customer' || i || '@busbuddy.demo',
            '+91982002' || LPAD(i::TEXT, 4, '0'),
            20 + (i % 35),
            CASE WHEN i % 2 = 0 THEN 'FEMALE' ELSE 'MALE' END,
            v_cities[((i - 1) % array_length(v_cities, 1)) + 1],
            CASE WHEN i = 49 THEN 'INACTIVE' ELSE 'ACTIVE' END,
            TRUE
        );
    END LOOP;

    SELECT ARRAY(SELECT id FROM customers ORDER BY created_at, email) INTO v_cust_ids;

    -- 7. 32 Sample Bookings with Seats, Passengers, Payments & Notifications
    FOR i IN 1..32 LOOP
        v_trip_id := v_trip_ids[((i - 1) % 36) + 1];
        IF i > 22 THEN
            v_trip_id := v_trip_ids[37 + ((i - 23) % 9)];
        END IF;

        v_booking_id := gen_random_uuid();
        v_pnr := 'BBDEMO' || LPAD(i::TEXT, 4, '0');

        IF i <= 18 THEN
            v_status := 'CONFIRMED';
            v_bdate := NOW() - ((i % 10) || ' days')::INTERVAL;
        ELSIF i <= 22 THEN
            v_status := 'CANCELLED';
            v_bdate := NOW() - ((i % 8) || ' days')::INTERVAL;
        ELSE
            v_status := 'COMPLETED';
            v_bdate := NOW() - (((i - 22) * 14) || ' days')::INTERVAL;
        END IF;

        SELECT id, seat_number, fare INTO v_seat_id, v_seat_no, v_seat_fare
        FROM seats
        WHERE trip_id = v_trip_id AND status = 'AVAILABLE'
        ORDER BY seat_number
        LIMIT 1;

        IF v_seat_id IS NOT NULL THEN
            INSERT INTO bookings (id, pnr, customer_id, trip_id, booked_by_user_id, booking_date, passenger_count, base_fare, tax_amount, total_amount, booking_status, boarding_point, dropping_point, cancellation_reason, cancelled_at, is_demo)
            SELECT
                v_booking_id,
                v_pnr,
                v_cust_ids[((i - 1) % 20) + 1],
                v_trip_id,
                CASE WHEN i % 3 = 0 THEN v_staff_id ELSE v_cust_user_id END,
                v_bdate,
                1,
                v_seat_fare,
                ROUND(v_seat_fare * 0.05, 2),
                v_seat_fare + ROUND(v_seat_fare * 0.05, 2),
                v_status,
                SPLIT_PART(t.boarding_points, ',', 1),
                SPLIT_PART(t.dropping_points, ',', 1),
                CASE WHEN v_status = 'CANCELLED' THEN 'Demo schedule change' ELSE NULL END,
                CASE WHEN v_status = 'CANCELLED' THEN v_bdate + INTERVAL '2 hours' ELSE NULL END,
                TRUE
            FROM trips t WHERE t.id = v_trip_id;

            INSERT INTO booking_passengers (booking_id, trip_id, seat_id, seat_number, full_name, age, gender, phone, email, seat_fare, is_active)
            SELECT v_booking_id, v_trip_id, v_seat_id, v_seat_no, c.full_name, COALESCE(c.age, 25), COALESCE(c.gender, 'MALE'), c.phone, c.email, v_seat_fare, (v_status <> 'CANCELLED')
            FROM customers c WHERE c.id = v_cust_ids[((i - 1) % 20) + 1];

            IF v_status <> 'CANCELLED' THEN
                UPDATE seats SET status = 'BOOKED' WHERE id = v_seat_id;
                UPDATE trips SET available_seats = available_seats - 1 WHERE id = v_trip_id;
            END IF;

            INSERT INTO payments (booking_id, transaction_ref, payment_mode, amount, currency, payment_status, is_demo, paid_at, refunded_at)
            VALUES (
                v_booking_id,
                'BBDEMOPAY-' || LPAD(i::TEXT, 4, '0'),
                CASE WHEN i % 3 = 0 THEN 'DEMO_CARD' WHEN i % 2 = 0 THEN 'DEMO_UPI' ELSE 'DEMO_NETBANKING' END,
                v_seat_fare + ROUND(v_seat_fare * 0.05, 2),
                'INR',
                CASE WHEN v_status = 'CANCELLED' THEN 'REFUNDED' ELSE 'SUCCESS' END,
                TRUE,
                v_bdate,
                CASE WHEN v_status = 'CANCELLED' THEN v_bdate + INTERVAL '2 hours' ELSE NULL END
            );
        END IF;
    END LOOP;

    -- 8. Sample Notifications & Audit Logs
    INSERT INTO notifications (user_id, channel, title, message, is_read) VALUES
        (v_cust_user_id, 'IN_APP', 'Welcome to BusBuddy (Demo)', 'Your demo customer portal is active with seeded Indian intercity routes.', FALSE),
        (v_admin_id, 'IN_APP', 'Demo Fleet Seeded', '20 demo buses, 15 corridors, and 45 trips have been loaded for testing.', TRUE);

    INSERT INTO audit_logs (actor_user_id, actor_email, actor_role, action, entity_type, entity_id, details) VALUES
        (v_admin_id, 'admin@busbuddy.demo', 'ADMIN', 'DEMO_SEED_INITIALIZED', 'SYSTEM', 'V2', 'Seeded realistic Indian demo dataset (20 buses, 15 routes, 45 trips, 50 customers, 32 bookings)');
END $$;
