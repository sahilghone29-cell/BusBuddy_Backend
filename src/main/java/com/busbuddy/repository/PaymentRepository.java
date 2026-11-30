package com.busbuddy.repository;

import com.busbuddy.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    Optional<Payment> findTopByBookingIdOrderByCreatedAtDesc(UUID bookingId);
    List<Payment> findByBookingIdOrderByCreatedAtDesc(UUID bookingId);
    Optional<Payment> findByTransactionRef(String transactionRef);
    Optional<Payment> findFirstByGatewayOrderId(String gatewayOrderId);
    List<Payment> findByBookingCustomerUserIdOrderByCreatedAtDesc(UUID userId);
}
