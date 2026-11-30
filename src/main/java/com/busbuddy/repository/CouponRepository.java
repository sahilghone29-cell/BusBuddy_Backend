package com.busbuddy.repository;

import com.busbuddy.entity.Coupon;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CouponRepository extends JpaRepository<Coupon, UUID> {
    Optional<Coupon> findFirstByCodeIgnoreCase(String code);
    List<Coupon> findByActiveTrueOrderByCreatedAtDesc();
    List<Coupon> findAllByOrderByCreatedAtDesc();
}
