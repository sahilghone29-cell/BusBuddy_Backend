package com.busbuddy.dto.production;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public class ProductionDtos {

    public record OperatorRequest(
            @NotBlank @Size(max = 40) String operatorCode,
            @NotBlank @Size(max = 160) String operatorName,
            @NotBlank String operatorCategory,
            String stateName,
            String websiteUrl,
            String logoUrl,
            String registrationNumber,
            @Email String contactEmail,
            String contactPhone,
            String officeAddress,
            String cancellationPolicy
    ) {}

    public record OperatorVerifyRequest(
            @NotBlank String verificationStatus
    ) {}

    public record OperatorAdminDto(
            UUID id,
            String operatorCode,
            String operatorName,
            String operatorCategory,
            String stateName,
            String websiteUrl,
            String logoUrl,
            String registrationNumber,
            String contactEmail,
            String contactPhone,
            String officeAddress,
            String cancellationPolicy,
            String dataSource,
            String licenseNote,
            boolean verified,
            String verificationStatus,
            OffsetDateTime createdAt
    ) {}

    public record CouponRequest(
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 120) String title,
            String description,
            @NotNull @Min(1) @Max(90) Integer discountPercent,
            @NotNull @DecimalMin("0.00") BigDecimal maxDiscount,
            @NotNull @DecimalMin("0.00") BigDecimal minOrderAmount,
            @NotNull @Min(1) Integer usageLimit,
            OffsetDateTime validUntil,
            boolean active
    ) {}

    public record CouponDto(
            UUID id,
            String code,
            String title,
            String description,
            Integer discountPercent,
            BigDecimal maxDiscount,
            BigDecimal minOrderAmount,
            OffsetDateTime validFrom,
            OffsetDateTime validUntil,
            Integer usageLimit,
            Integer usedCount,
            boolean active
    ) {}

    public record CouponValidationDto(
            boolean valid,
            String code,
            BigDecimal discountAmount,
            String message
    ) {}

    public record RefundRequest(
            @NotNull UUID bookingId,
            @NotBlank @Size(max = 255) String reason
    ) {}

    public record RefundProcessRequest(
            @NotBlank String status,
            String gatewayRefundId
    ) {}

    public record RefundDto(
            UUID id,
            UUID bookingId,
            String bookingPnr,
            UUID paymentId,
            BigDecimal amount,
            String reason,
            String status,
            String gatewayRefundId,
            String processedBy,
            OffsetDateTime processedAt,
            OffsetDateTime createdAt
    ) {}

    public record ReviewRequest(
            @NotNull UUID bookingId,
            @NotNull @Min(1) @Max(5) Integer rating,
            @NotBlank @Size(min = 5, max = 1000) String comment
    ) {}

    public record ReviewDto(
            UUID id,
            UUID bookingId,
            String operatorName,
            String reviewerName,
            Integer rating,
            String comment,
            boolean verifiedBooking,
            String status,
            OffsetDateTime createdAt
    ) {}
}
