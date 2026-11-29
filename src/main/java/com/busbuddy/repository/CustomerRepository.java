package com.busbuddy.repository;

import com.busbuddy.entity.Customer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {
    Optional<Customer> findByUserId(UUID userId);
    Optional<Customer> findByEmailIgnoreCase(String email);

    @Query("""
        SELECT c FROM Customer c
        WHERE (:q IS NULL OR :q = '' OR
               LOWER(c.fullName) LIKE LOWER(CONCAT('%', :q, '%')) OR
               LOWER(c.email) LIKE LOWER(CONCAT('%', :q, '%')) OR
               LOWER(c.phone) LIKE LOWER(CONCAT('%', :q, '%')) OR
               LOWER(COALESCE(c.city, '')) LIKE LOWER(CONCAT('%', :q, '%')))
        """)
    Page<Customer> search(@Param("q") String q, Pageable pageable);
}
