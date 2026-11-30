package com.busbuddy.controller;

import com.busbuddy.dto.ApiResponse;
import com.busbuddy.dto.payment.PaymentDtos.*;
import com.busbuddy.security.CustomUserDetails;
import com.busbuddy.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @GetMapping("/api/public/payments/config")
    public ResponseEntity<ApiResponse<PaymentConfigDto>> getPublicConfig() {
        return ResponseEntity.ok(ApiResponse.ok(paymentService.getPublicConfig()));
    }

    @PostMapping("/api/payments")
    public ResponseEntity<ApiResponse<PaymentDto>> processPayment(@Valid @RequestBody PaymentRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Payment processed", paymentService.processPayment(request)));
    }

    @PostMapping("/api/payments/razorpay/order")
    public ResponseEntity<ApiResponse<RazorpayOrderResponse>> createRazorpayOrder(@Valid @RequestBody RazorpayOrderRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(paymentService.createRazorpayOrder(request.bookingId())));
    }

    @PostMapping("/api/payments/razorpay/verify")
    public ResponseEntity<ApiResponse<PaymentDto>> verifyRazorpayPayment(@Valid @RequestBody PaymentRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Payment verified", paymentService.processPayment(request)));
    }

    @PostMapping("/api/payments/manual-upi")
    public ResponseEntity<ApiResponse<PaymentDto>> submitManualUpi(@Valid @RequestBody ManualUpiSubmitRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Manual UPI reference recorded — pending operator verification", paymentService.submitManualUpi(request)));
    }

    @PatchMapping("/api/payments/{id}/verify-manual")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<PaymentDto>> verifyManualPayment(
            @PathVariable UUID id,
            @RequestBody ManualVerifyRequest request,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Payment verification updated",
                paymentService.verifyManualPayment(id, request, user.getUsername())));
    }

    @PostMapping("/api/payments/razorpay/webhook")
    public ResponseEntity<ApiResponse<Void>> handleWebhook(
            @RequestBody String rawPayload,
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature
    ) {
        paymentService.handleRazorpayWebhook(rawPayload, signature);
        return ResponseEntity.ok(ApiResponse.ok("Webhook verified", null));
    }

    @GetMapping("/api/payments/{id}")
    public ResponseEntity<ApiResponse<PaymentDto>> getPayment(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(paymentService.getPayment(id)));
    }
}
