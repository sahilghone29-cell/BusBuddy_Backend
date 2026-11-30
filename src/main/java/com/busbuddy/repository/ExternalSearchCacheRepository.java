package com.busbuddy.repository;

import com.busbuddy.entity.ExternalSearchCache;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ExternalSearchCacheRepository extends JpaRepository<ExternalSearchCache, UUID> {
    @Query("SELECT c FROM ExternalSearchCache c WHERE LOWER(c.sourceCity) = LOWER(:src) " +
           "AND LOWER(c.destinationCity) = LOWER(:dst) AND c.travelDate = :travelDate AND c.provider = :provider")
    Optional<ExternalSearchCache> findCacheEntry(@Param("src") String sourceCity,
                                                 @Param("dst") String destinationCity,
                                                 @Param("travelDate") String travelDate,
                                                 @Param("provider") String provider);
}
