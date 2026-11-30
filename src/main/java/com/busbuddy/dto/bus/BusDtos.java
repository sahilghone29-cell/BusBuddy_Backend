package com.busbuddy.dto.bus;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public class BusDtos {

    public record BusRequest(
            @NotBlank(message = "Bus code is required")
            @Size(max = 30)
            String busCode,

            @NotBlank(message = "Registration number is required")
            @Size(max = 30)
            String registrationNumber,

            @NotBlank(message = "Operator name is required")
            @Size(max = 120)
            String operatorName,

            @NotBlank(message = "Bus name is required")
            @Size(max = 120)
            String busName,

            @NotBlank(message = "Bus type is required")
            String busType,

            @NotBlank(message = "AC type is required (AC or NON_AC)")
            String acType,

            @NotBlank(message = "Seat layout type is required (SLEEPER, SEATER, SEATER_SLEEPER)")
            String seatLayoutType,

            @NotNull(message = "Seating capacity is required")
            @Min(10) @Max(80)
            Integer seatingCapacity,

            List<String> amenities,
            String operationalStatus
    ) {}

    public record BusDto(
            UUID id,
            String busCode,
            String registrationNumber,
            String operatorName,
            String busName,
            String busType,
            String acType,
            String seatLayoutType,
            Integer seatingCapacity,
            List<String> amenities,
            String operationalStatus,
            boolean demo,
            OffsetDateTime createdAt,
            String dataSource,
            String operatorCategory,
            String stateName,
            String sourceAttribution
    ) {}
}
