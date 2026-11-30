package com.busbuddy.repository;

import com.busbuddy.entity.Bus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface BusRepository extends JpaRepository<Bus, UUID> {
    boolean existsByRegistrationNumberIgnoreCase(String registrationNumber);
    boolean existsByBusCodeIgnoreCase(String busCode);
    Optional<Bus> findFirstByBusCodeIgnoreCase(String busCode);
    long countByOperationalStatus(String operationalStatus);

    @Query("""
        SELECT b FROM Bus b
        WHERE (:q IS NULL OR :q = '' OR
               LOWER(b.busName) LIKE LOWER(CONCAT('%', :q, '%')) OR
               LOWER(b.operatorName) LIKE LOWER(CONCAT('%', :q, '%')) OR
               LOWER(b.registrationNumber) LIKE LOWER(CONCAT('%', :q, '%')) OR
               LOWER(b.busCode) LIKE LOWER(CONCAT('%', :q, '%')))
          AND (:status IS NULL OR :status = '' OR b.operationalStatus = :status)
        """)
    Page<Bus> search(@Param("q") String q, @Param("status") String status, Pageable pageable);
}
