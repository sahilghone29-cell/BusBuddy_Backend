package com.busbuddy.repository;

import com.busbuddy.entity.BookingPassenger;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BookingPassengerRepository extends JpaRepository<BookingPassenger, UUID> {
    List<BookingPassenger> findByBookingId(UUID bookingId);
    boolean existsByTripIdAndSeatIdInAndIsActiveTrue(UUID tripId, List<UUID> seatIds);
}
