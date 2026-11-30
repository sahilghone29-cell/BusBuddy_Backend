package com.busbuddy.service;

import com.busbuddy.dto.auth.AuthDtos.*;
import com.busbuddy.entity.Customer;
import com.busbuddy.entity.Role;
import com.busbuddy.entity.RoleName;
import com.busbuddy.entity.User;
import com.busbuddy.exception.BusinessRuleException;
import com.busbuddy.exception.ResourceNotFoundException;
import com.busbuddy.repository.CustomerRepository;
import com.busbuddy.repository.RoleRepository;
import com.busbuddy.repository.UserRepository;
import com.busbuddy.security.CustomUserDetails;
import com.busbuddy.security.JwtService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final AuditLogService auditLogService;

    public AuthService(
            UserRepository userRepository,
            RoleRepository roleRepository,
            CustomerRepository customerRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthenticationManager authenticationManager,
            AuditLogService auditLogService
    ) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.customerRepository = customerRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authenticationManager = authenticationManager;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String normalizedEmail = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new BusinessRuleException("An account with this email already exists.");
        }

        Role customerRole = roleRepository.findByName(RoleName.CUSTOMER)
                .orElseThrow(() -> new ResourceNotFoundException("CUSTOMER role not configured."));

        User user = new User();
        user.setFullName(req.fullName().trim());
        user.setEmail(normalizedEmail);
        user.setPhone(req.phone().trim());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setRole(customerRole);
        user.setStatus("ACTIVE");
        user.setDemo(false);
        user = userRepository.save(user);

        Customer customer = new Customer();
        customer.setUser(user);
        customer.setFullName(user.getFullName());
        customer.setEmail(user.getEmail());
        customer.setPhone(user.getPhone());
        customer.setCity(req.city());
        customer.setStatus("ACTIVE");
        customer.setDemo(false);
        customer = customerRepository.save(customer);

        auditLogService.log("USER_REGISTERED", "USER", user.getId().toString(),
                "Registered customer account: " + user.getEmail());

        return buildAuthResponse(user, customer);
    }

    public AuthResponse login(LoginRequest req) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(req.email().trim().toLowerCase(), req.password())
        );

        User user = userRepository.findByEmailIgnoreCase(req.email().trim())
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            throw new BusinessRuleException("Account is " + user.getStatus() + ". Contact support.");
        }

        Customer customer = customerRepository.findByUserId(user.getId()).orElse(null);
        return buildAuthResponse(user, customer);
    }

    @Transactional
    public String forgotPassword(ForgotPasswordRequest req) {
        User user = userRepository.findByEmailIgnoreCase(req.email().trim())
                .orElseThrow(() -> new ResourceNotFoundException("No account found for email: " + req.email()));

        String token = "BB-RST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        user.setResetToken(token);
        user.setResetTokenExpiry(OffsetDateTime.now().plusMinutes(30));
        userRepository.save(user);

        auditLogService.log("PASSWORD_RESET_REQUESTED", "USER", user.getId().toString(),
                "Demo password reset token generated for " + user.getEmail());
        return token;
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest req) {
        User user = userRepository.findByResetToken(req.token().trim())
                .orElseThrow(() -> new BusinessRuleException("Invalid or expired reset token."));

        if (user.getResetTokenExpiry() == null || user.getResetTokenExpiry().isBefore(OffsetDateTime.now())) {
            throw new BusinessRuleException("Reset token has expired. Please request a new one.");
        }

        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        user.setResetToken(null);
        user.setResetTokenExpiry(null);
        userRepository.save(user);

        auditLogService.log("PASSWORD_RESET_COMPLETED", "USER", user.getId().toString(),
                "Password updated for " + user.getEmail());
    }

    public UserSummaryDto getCurrentUser(String email) {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        Customer customer = customerRepository.findByUserId(user.getId()).orElse(null);
        return toSummary(user, customer);
    }

    private AuthResponse buildAuthResponse(User user, Customer customer) {
        CustomUserDetails details = new CustomUserDetails(user);
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", user.getId().toString());
        claims.put("role", user.getRole().getName().name());
        if (customer != null) {
            claims.put("customerId", customer.getId().toString());
        }
        String token = jwtService.generateToken(details, claims);
        return new AuthResponse(token, "Bearer", jwtService.getExpirationMs(), toSummary(user, customer));
    }

    private UserSummaryDto toSummary(User user, Customer customer) {
        return new UserSummaryDto(
                user.getId().toString(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getRole().getName().name(),
                user.getStatus(),
                customer != null ? customer.getId().toString() : null,
                user.isDemo()
        );
    }
}
