package com.busbuddy.dto.booking;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public class BookingDtos {

    public record PassengerRequest(
            @NotNull(message = "Seat ID is required")
            UUID seatId,

            @NotBlank(message = "Passenger name is required")
            @Size(min = 2, max = 120)
            String fullName,

            @NotNull(message = "Age is required")
            @Min(1) @Max(120)
            Integer age,

            @NotBlank(message = "Gender is required (MALE, FEMALE, OTHER)")
            String gender,

            @NotBlank(message = "Phone number is required")
            @Pattern(regexp = "^[0-9+\\-\\s]{10,15}$", message = "Phone must be 10-15 digits")
            String phone,

            @NotBlank(message = "Email is required")
            @Email(message = "Invalid email format")
            String email
    ) {}

    public record BookingRequest(
            @NotNull(message = "Trip ID is required")
            UUID tripId,

            UUID customerId,

            @NotBlank(message = "Boarding point is required")
            String boardingPoint,

            @NotBlank(message = "Dropping point is required")
            String droppingPoint,

            @NotEmpty(message = "At least one passenger/seat must be selected")
            @Valid
            List<PassengerRequest> passengers,

            String paymentMode,
            boolean autoConfirmDemoPayment,
            String couponCode
    ) {
        public BookingRequest(
                UUID tripId,
                UUID customerId,
                String boardingPoint,
                String droppingPoint,
                List<PassengerRequest> passengers,
                String paymentMode,
                boolean autoConfirmDemoPayment
        ) {
            this(tripId, customerId, boardingPoint, droppingPoint, passengers, paymentMode, autoConfirmDemoPayment, null);
        }
    }

    public record CancelBookingRequest(
            String reason
    ) {}

    public record BookingStatusUpdateRequest(
            @NotBlank(message = "Status is required")
            String status
    ) {}

    public record BookingPassengerDto(
            UUID id,
            UUID seatId,
            String seatNumber,
            String fullName,
            Integer age,
            String gender,
            String phone,
            String email,
            BigDecimal seatFare,
            boolean active
    ) {}

    public record PaymentSummaryDto(
            UUID id,
            String transactionRef,
            String paymentMode,
            BigDecimal amount,
            String currency,
            String paymentStatus,
            boolean demo,
            OffsetDateTime paidAt,
            OffsetDateTime refundedAt
    ) {}

    public record BookingDto(
            UUID id,
            String pnr,
            UUID customerId,
            String customerName,
            String customerEmail,
            String customerPhone,
            UUID tripId,
            String tripCode,
            String operatorName,
            String busName,
            String busType,
            String sourceCity,
            String destinationCity,
            OffsetDateTime departureTime,
            OffsetDateTime arrivalTime,
            OffsetDateTime bookingDate,
            Integer passengerCount,
            BigDecimal baseFare,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            String couponCode,
            BigDecimal discountAmount,
            String bookingStatus,
            String boardingPoint,
            String droppingPoint,
            String cancellationReason,
            OffsetDateTime cancelledAt,
            boolean demo,
            List<BookingPassengerDto> passengers,
            PaymentSummaryDto payment
    ) {}
}
