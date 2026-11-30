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
            String gatewaySignature,
            String utrReference,
            String paymentMethodDetail
    ) {}

    public record RazorpayOrderRequest(
            @NotNull UUID bookingId
    ) {}

    public record RazorpayOrderResponse(
            boolean configured,
            String keyId,
            String orderId,
            long amountPaise,
            String currency,
            String bookingPnr,
            String message
    ) {}

    public record ManualUpiSubmitRequest(
            @NotNull UUID bookingId,
            @NotBlank @jakarta.validation.constraints.Size(min = 6, max = 100) String utrReference
    ) {}

    public record ManualVerifyRequest(
            boolean approved,
            String note
    ) {}

    public record PaymentConfigDto(
            boolean razorpayConfigured,
            String razorpayKeyId,
            String paymentMode,
            boolean manualUpiEnabled,
            String manualUpiId,
            String manualUpiName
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
            String utrReference,
            String gatewayOrderId,
            String paymentMethodDetail,
            OffsetDateTime paidAt,
            OffsetDateTime refundedAt,
            OffsetDateTime createdAt
    ) {}
}
