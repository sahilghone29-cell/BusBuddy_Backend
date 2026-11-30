package com.busbuddy.repository;

import com.busbuddy.entity.Route;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RouteRepository extends JpaRepository<Route, UUID> {
    boolean existsByRouteCodeIgnoreCase(String routeCode);
    Optional<Route> findByRouteCodeIgnoreCase(String routeCode);
    List<Route> findByStatus(String status);

    @Query("""
        SELECT r FROM Route r
        WHERE (:q IS NULL OR :q = '' OR
               LOWER(r.sourceCity) LIKE LOWER(CONCAT('%', :q, '%')) OR
               LOWER(r.destinationCity) LIKE LOWER(CONCAT('%', :q, '%')) OR
               LOWER(r.routeCode) LIKE LOWER(CONCAT('%', :q, '%')))
        """)
    Page<Route> search(@Param("q") String q, Pageable pageable);

    @Query("SELECT DISTINCT r.sourceCity FROM Route r WHERE r.status = 'ACTIVE' ORDER BY r.sourceCity")
    List<String> findDistinctSourceCities();

    @Query("SELECT DISTINCT r.destinationCity FROM Route r WHERE r.status = 'ACTIVE' ORDER BY r.destinationCity")
    List<String> findDistinctDestinationCities();
}
