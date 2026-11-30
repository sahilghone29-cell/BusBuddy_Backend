package com.busbuddy.repository;

import com.busbuddy.entity.Refund;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RefundRepository extends JpaRepository<Refund, UUID> {
    List<Refund> findByBookingCustomerUserIdOrderByCreatedAtDesc(UUID userId);
    List<Refund> findAllByOrderByCreatedAtDesc();
    boolean existsByBookingIdAndStatusIn(UUID bookingId, List<String> statuses);
}
