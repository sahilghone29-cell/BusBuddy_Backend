package com.busbuddy.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class AuthDtos {

    public record LoginRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Invalid email format")
            String email,

            @NotBlank(message = "Password is required")
            String password
    ) {}

    public record RegisterRequest(
            @NotBlank(message = "Full name is required")
            @Size(min = 2, max = 120)
            String fullName,

            @NotBlank(message = "Email is required")
            @Email(message = "Invalid email format")
            String email,

            @NotBlank(message = "Phone number is required")
            @Pattern(regexp = "^[0-9+\\-\\s]{10,15}$", message = "Phone number must be 10-15 digits")
            String phone,

            @NotBlank(message = "Password is required")
            @Size(min = 6, max = 100, message = "Password must be at least 6 characters")
            String password,

            String city
    ) {}

    public record ForgotPasswordRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Invalid email format")
            String email
    ) {}

    public record ResetPasswordRequest(
            @NotBlank(message = "Reset token is required")
            String token,

            @NotBlank(message = "New password is required")
            @Size(min = 6, max = 100, message = "Password must be at least 6 characters")
            String newPassword
    ) {}

    public record VerifyOtpRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Invalid email format")
            String email,

            @NotBlank(message = "OTP is required")
            String otp
    ) {}

    public record ProfileUpdateRequest(
            @NotBlank(message = "Full name is required")
            @Size(min = 2, max = 120)
            String fullName,

            @NotBlank(message = "Phone number is required")
            @Pattern(regexp = "^[0-9+\\-\\s]{10,15}$", message = "Phone number must be 10-15 digits")
            String phone,

            String city,
            String dateOfBirth,
            String preferredLanguage
    ) {}

    public record SavedPassengerRequest(
            @NotBlank(message = "Passenger name is required")
            @Size(min = 2, max = 120)
            String fullName,

            @jakarta.validation.constraints.NotNull @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(120)
            Integer age,

            @NotBlank
            String gender,

            @NotBlank
            @Pattern(regexp = "^[0-9+\\-\\s]{10,15}$")
            String phone,

            @NotBlank
            @Email
            String email
    ) {}

    public record SavedPassengerDto(
            String id,
            String fullName,
            Integer age,
            String gender,
            String phone,
            String email
    ) {}

    public record UserSummaryDto(
            String id,
            String fullName,
            String email,
            String phone,
            String role,
            String status,
            String customerId,
            boolean demo,
            boolean emailVerified,
            String preferredLanguage,
            String city,
            String dateOfBirth
    ) {}

    public record AuthResponse(
            String token,
            String tokenType,
            long expiresInMs,
            UserSummaryDto user
    ) {}
}
