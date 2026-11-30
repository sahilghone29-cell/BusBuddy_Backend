package com.busbuddy.repository;

import com.busbuddy.entity.Review;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ReviewRepository extends JpaRepository<Review, UUID> {
    List<Review> findByStatusOrderByCreatedAtDesc(String status);
    List<Review> findByOperatorNameIgnoreCaseAndStatusOrderByCreatedAtDesc(String operatorName, String status);
    List<Review> findAllByOrderByCreatedAtDesc();
    boolean existsByBookingId(UUID bookingId);
}
