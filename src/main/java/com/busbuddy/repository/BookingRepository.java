package com.busbuddy.repository;

import com.busbuddy.entity.Booking;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<Booking, UUID>, JpaSpecificationExecutor<Booking> {
    Optional<Booking> findByPnrIgnoreCase(String pnr);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Booking b WHERE b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") UUID id);

    List<Booking> findByCustomerIdOrderByBookingDateDesc(UUID customerId);

    long countByBookingStatus(String bookingStatus);

    @Query("SELECT COALESCE(SUM(b.totalAmount), 0) FROM Booking b WHERE b.bookingStatus IN ('CONFIRMED', 'COMPLETED')")
    BigDecimal sumConfirmedRevenue();

    List<Booking> findTop6ByOrderByBookingDateDesc();

    List<Booking> findByBookingDateBetweenOrderByBookingDateAsc(OffsetDateTime from, OffsetDateTime to);
}
