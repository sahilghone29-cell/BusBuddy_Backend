package com.busbuddy.repository;

import com.busbuddy.entity.Seat;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface SeatRepository extends JpaRepository<Seat, UUID> {
    List<Seat> findByTripIdOrderByDeckAscRowNoAscColNoAsc(UUID tripId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Seat s WHERE s.trip.id = :tripId AND s.id IN :seatIds")
    List<Seat> findAllByTripIdAndIdInForUpdate(@Param("tripId") UUID tripId, @Param("seatIds") List<UUID> seatIds);

    long countByTripIdAndStatus(UUID tripId, String status);
}
