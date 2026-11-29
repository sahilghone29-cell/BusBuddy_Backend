package com.busbuddy.dto.payment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public class PaymentDtos {

    public record PaymentRequest(
            @NotNull(message = "Booking ID is required")
            UUID bookingId,

            @NotBlank(message = "Payment mode is required")
            String paymentMode,

            boolean simulateFailure,
            String gatewayPaymentId,
            String gatewayOrderId,
            String gatewaySignature
    ) {}

    public record PaymentDto(
            UUID id,
            UUID bookingId,
            String bookingPnr,
            String transactionRef,
            String paymentMode,
            BigDecimal amount,
            String currency,
            String paymentStatus,
            boolean demo,
            OffsetDateTime paidAt,
            OffsetDateTime refundedAt,
            OffsetDateTime createdAt
    ) {}
}
