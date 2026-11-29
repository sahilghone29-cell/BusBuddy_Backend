package com.busbuddy.repository;

import com.busbuddy.entity.Trip;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TripRepository extends JpaRepository<Trip, UUID>, JpaSpecificationExecutor<Trip> {
    boolean existsByTripCodeIgnoreCase(String tripCode);
    boolean existsByBusId(UUID busId);
    boolean existsByRouteId(UUID routeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Trip t WHERE t.id = :id")
    Optional<Trip> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
        SELECT t FROM Trip t
        WHERE t.bus.id = :busId
          AND t.tripStatus <> 'CANCELLED'
          AND t.departureTime < :arrivalTime
          AND t.arrivalTime > :departureTime
        """)
    List<Trip> findOverlappingTripsForNew(
            @Param("busId") UUID busId,
            @Param("departureTime") OffsetDateTime departureTime,
            @Param("arrivalTime") OffsetDateTime arrivalTime
    );

    @Query("""
        SELECT t FROM Trip t
        WHERE t.bus.id = :busId
          AND t.tripStatus <> 'CANCELLED'
          AND t.id <> :excludeTripId
          AND t.departureTime < :arrivalTime
          AND t.arrivalTime > :departureTime
        """)
    List<Trip> findOverlappingTripsExcluding(
            @Param("busId") UUID busId,
            @Param("departureTime") OffsetDateTime departureTime,
            @Param("arrivalTime") OffsetDateTime arrivalTime,
            @Param("excludeTripId") UUID excludeTripId
    );

    long countByTripStatusAndDepartureTimeAfter(String tripStatus, OffsetDateTime after);

    List<Trip> findTop6ByTripStatusAndDepartureTimeAfterOrderByDepartureTimeAsc(String tripStatus, OffsetDateTime after);
}
