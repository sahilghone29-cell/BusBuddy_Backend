package com.busbuddy.repository;

import com.busbuddy.entity.IndianCity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IndianCityRepository extends JpaRepository<IndianCity, UUID> {
    @Query("SELECT c.cityName FROM IndianCity c ORDER BY c.cityName ASC")
    List<String> findAllCityNames();

    List<IndianCity> findAllByOrderByCityNameAsc();

    Optional<IndianCity> findFirstByCityNameIgnoreCase(String cityName);

    List<IndianCity> findByStateNameIgnoreCaseOrderByCityNameAsc(String stateName);
}
