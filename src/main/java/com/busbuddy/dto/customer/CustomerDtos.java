package com.busbuddy.dto.customer;

import jakarta.validation.constraints.*;
import java.time.OffsetDateTime;
import java.util.UUID;

public class CustomerDtos {

    public record CustomerRequest(
            @NotBlank(message = "Full name is required")
            @Size(min = 2, max = 120)
            String fullName,

            @NotBlank(message = "Email is required")
            @Email(message = "Invalid email format")
            String email,

            @NotBlank(message = "Phone number is required")
            @Pattern(regexp = "^[0-9+\\-\\s]{10,15}$", message = "Phone number must be 10-15 digits")
            String phone,

            @Min(1) @Max(120)
            Integer age,

            String gender,
            String city,
            String status
    ) {}

    public record CustomerDto(
            UUID id,
            UUID userId,
            String fullName,
            String email,
            String phone,
            Integer age,
            String gender,
            String city,
            String status,
            boolean demo,
            long totalBookings,
            OffsetDateTime createdAt
    ) {}
}
