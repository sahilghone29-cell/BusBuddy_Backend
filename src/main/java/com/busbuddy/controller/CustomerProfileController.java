package com.busbuddy.controller;

import com.busbuddy.dto.ApiResponse;
import com.busbuddy.dto.auth.AuthDtos.*;
import com.busbuddy.dto.payment.PaymentDtos.PaymentDto;
import com.busbuddy.dto.production.ProductionDtos.RefundDto;
import com.busbuddy.entity.Customer;
import com.busbuddy.entity.Notification;
import com.busbuddy.entity.SavedPassenger;
import com.busbuddy.entity.User;
import com.busbuddy.exception.ResourceNotFoundException;
import com.busbuddy.mapper.DtoMapper;
import com.busbuddy.repository.*;
import com.busbuddy.security.CustomUserDetails;
import com.busbuddy.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/profile")
public class CustomerProfileController {

    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final SavedPassengerRepository savedPassengerRepository;
    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final NotificationRepository notificationRepository;
    private final AuthService authService;
    private final DtoMapper mapper;

    public CustomerProfileController(
            UserRepository userRepository,
            CustomerRepository customerRepository,
            SavedPassengerRepository savedPassengerRepository,
            PaymentRepository paymentRepository,
            RefundRepository refundRepository,
            NotificationRepository notificationRepository,
            AuthService authService,
            DtoMapper mapper
    ) {
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.savedPassengerRepository = savedPassengerRepository;
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.notificationRepository = notificationRepository;
        this.authService = authService;
        this.mapper = mapper;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<UserSummaryDto>> getProfile(@AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(authService.getCurrentUser(principal.getUsername())));
    }

    @PutMapping
    @Transactional
    public ResponseEntity<ApiResponse<UserSummaryDto>> updateProfile(
            @Valid @RequestBody ProfileUpdateRequest req,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        user.setFullName(req.fullName().trim());
        user.setPhone(req.phone().trim());
        userRepository.save(user);

        Customer customer = customerRepository.findByUserId(user.getId()).orElse(null);
        if (customer != null) {
            customer.setFullName(user.getFullName());
            customer.setPhone(user.getPhone());
            customer.setCity(req.city() != null ? req.city().trim() : customer.getCity());
            if (req.preferredLanguage() != null && !req.preferredLanguage().isBlank()) {
                customer.setPreferredLanguage(req.preferredLanguage().trim().toLowerCase());
            }
            if (req.dateOfBirth() != null && !req.dateOfBirth().isBlank()) {
                customer.setDateOfBirth(LocalDate.parse(req.dateOfBirth().trim()));
            }
            customer = customerRepository.save(customer);
        }
        return ResponseEntity.ok(ApiResponse.ok("Profile updated", authService.toSummary(user, customer)));
    }

    @GetMapping("/passengers")
    public ResponseEntity<ApiResponse<List<SavedPassengerDto>>> listSavedPassengers(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        List<SavedPassengerDto> list = savedPassengerRepository.findByUserIdOrderByCreatedAtDesc(principal.getId())
                .stream()
                .map(p -> new SavedPassengerDto(p.getId().toString(), p.getFullName(), p.getAge(), p.getGender(), p.getPhone(), p.getEmail()))
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(list));
    }

    @PostMapping("/passengers")
    @Transactional
    public ResponseEntity<ApiResponse<SavedPassengerDto>> addSavedPassenger(
            @Valid @RequestBody SavedPassengerRequest req,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        SavedPassenger sp = new SavedPassenger();
        sp.setUser(user);
        sp.setFullName(req.fullName().trim());
        sp.setAge(req.age());
        sp.setGender(req.gender().trim().toUpperCase());
        sp.setPhone(req.phone().trim());
        sp.setEmail(req.email().trim().toLowerCase());
        sp = savedPassengerRepository.save(sp);
        return ResponseEntity.ok(ApiResponse.ok("Saved passenger added",
                new SavedPassengerDto(sp.getId().toString(), sp.getFullName(), sp.getAge(), sp.getGender(), sp.getPhone(), sp.getEmail())));
    }

    @DeleteMapping("/passengers/{id}")
    @Transactional
    public ResponseEntity<ApiResponse<Void>> deleteSavedPassenger(
            @PathVariable UUID id,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        SavedPassenger sp = savedPassengerRepository.findByIdAndUserId(id, principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Saved passenger not found."));
        savedPassengerRepository.delete(sp);
        return ResponseEntity.ok(ApiResponse.ok("Saved passenger removed", null));
    }

    @GetMapping("/payments")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<List<PaymentDto>>> myPayments(@AuthenticationPrincipal CustomUserDetails principal) {
        List<PaymentDto> list = paymentRepository.findByBookingCustomerUserIdOrderByCreatedAtDesc(principal.getId())
                .stream().map(mapper::toPaymentDto).toList();
        return ResponseEntity.ok(ApiResponse.ok(list));
    }

    @GetMapping("/refunds")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<List<RefundDto>>> myRefunds(@AuthenticationPrincipal CustomUserDetails principal) {
        List<RefundDto> list = refundRepository.findByBookingCustomerUserIdOrderByCreatedAtDesc(principal.getId())
                .stream()
                .map(r -> new RefundDto(
                        r.getId(), r.getBooking().getId(), r.getBooking().getPnr(),
                        r.getPayment() != null ? r.getPayment().getId() : null,
                        r.getAmount(), r.getReason(), r.getStatus(), r.getGatewayRefundId(),
                        r.getProcessedBy(), r.getProcessedAt(), r.getCreatedAt()))
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(list));
    }

    @GetMapping("/notifications")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> myNotifications(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        List<Map<String, Object>> list = notificationRepository.findByUserIdOrderByCreatedAtDesc(principal.getId())
                .stream()
                .map(n -> Map.<String, Object>of(
                        "id", n.getId().toString(),
                        "channel", n.getChannel(),
                        "title", n.getTitle(),
                        "message", n.getMessage(),
                        "read", n.isRead(),
                        "createdAt", n.getCreatedAt().toString()
                )).toList();
        return ResponseEntity.ok(ApiResponse.ok(list));
    }

    @PatchMapping("/notifications/{id}/read")
    @Transactional
    public ResponseEntity<ApiResponse<Void>> markNotificationRead(
            @PathVariable UUID id,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        Notification n = notificationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found."));
        if (n.getUser() != null && n.getUser().getId().equals(principal.getId())) {
            n.setRead(true);
            notificationRepository.save(n);
        }
        return ResponseEntity.ok(ApiResponse.ok("Marked as read", null));
    }
}
