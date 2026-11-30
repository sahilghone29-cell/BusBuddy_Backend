package com.busbuddy.repository;

import com.busbuddy.entity.TransitOperator;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransitOperatorRepository extends JpaRepository<TransitOperator, UUID> {
    List<TransitOperator> findAllByOrderByOperatorCategoryAscOperatorNameAsc();
    List<TransitOperator> findByOperatorCategoryIgnoreCaseOrderByOperatorNameAsc(String operatorCategory);
    Optional<TransitOperator> findFirstByOperatorCodeIgnoreCase(String operatorCode);
}
