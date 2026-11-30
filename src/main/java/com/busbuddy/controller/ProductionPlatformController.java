package com.busbuddy.controller;

import com.busbuddy.dto.ApiResponse;
import com.busbuddy.dto.production.ProductionDtos.*;
import com.busbuddy.entity.*;
import com.busbuddy.exception.BusinessRuleException;
import com.busbuddy.exception.ResourceNotFoundException;
import com.busbuddy.repository.*;
import com.busbuddy.security.CustomUserDetails;
import com.busbuddy.service.AuditLogService;
import com.busbuddy.service.EmailNotificationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@RestController
public class ProductionPlatformController {

    private final TransitOperatorRepository operatorRepository;
    private final CouponRepository couponRepository;
    private final ReviewRepository reviewRepository;
    private final RefundRepository refundRepository;
    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final EmailNotificationService emailNotificationService;
    private final AuditLogService auditLogService;

    public ProductionPlatformController(
            TransitOperatorRepository operatorRepository,
            CouponRepository couponRepository,
            ReviewRepository reviewRepository,
            RefundRepository refundRepository,
            BookingRepository bookingRepository,
            PaymentRepository paymentRepository,
            UserRepository userRepository,
            EmailNotificationService emailNotificationService,
            AuditLogService auditLogService
    ) {
        this.operatorRepository = operatorRepository;
        this.couponRepository = couponRepository;
        this.reviewRepository = reviewRepository;
        this.refundRepository = refundRepository;
        this.bookingRepository = bookingRepository;
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
        this.emailNotificationService = emailNotificationService;
        this.auditLogService = auditLogService;
    }

    // ---------- OPERATORS (ADMIN CRUD + VERIFICATION) ----------
    @GetMapping("/api/admin/operators")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<List<OperatorAdminDto>>> listAdminOperators() {
        return ResponseEntity.ok(ApiResponse.ok(operatorRepository.findAllByOrderByOperatorCategoryAscOperatorNameAsc()
                .stream().map(this::toOperatorDto).toList()));
    }

    @PostMapping("/api/admin/operators")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<ApiResponse<OperatorAdminDto>> createOperator(@Valid @RequestBody OperatorRequest req) {
        if (operatorRepository.findFirstByOperatorCodeIgnoreCase(req.operatorCode().trim()).isPresent()) {
            throw new BusinessRuleException("Operator code already exists: " + req.operatorCode());
        }
        TransitOperator op = new TransitOperator();
        applyOperatorRequest(op, req);
        op.setDataSource("OPERATOR_PORTAL");
        op.setVerified(false);
        op.setVerificationStatus("PENDING");
        op = operatorRepository.save(op);
        auditLogService.log("OPERATOR_CREATED", "OPERATOR", op.getId().toString(), "Added operator " + op.getOperatorCode());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Operator registered (Pending Verification)", toOperatorDto(op)));
    }

    @PutMapping("/api/admin/operators/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<ApiResponse<OperatorAdminDto>> updateOperator(@PathVariable UUID id, @Valid @RequestBody OperatorRequest req) {
        TransitOperator op = operatorRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Operator not found."));
        applyOperatorRequest(op, req);
        op = operatorRepository.save(op);
        return ResponseEntity.ok(ApiResponse.ok("Operator updated", toOperatorDto(op)));
    }

    @PatchMapping("/api/admin/operators/{id}/verify")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<ApiResponse<OperatorAdminDto>> verifyOperator(@PathVariable UUID id, @Valid @RequestBody OperatorVerifyRequest req) {
        TransitOperator op = operatorRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Operator not found."));
        String st = req.verificationStatus().trim().toUpperCase();
        op.setVerificationStatus(st);
        op.setVerified("VERIFIED".equals(st));
        op = operatorRepository.save(op);
        auditLogService.log("OPERATOR_VERIFICATION_UPDATED", "OPERATOR", op.getId().toString(), op.getOperatorCode() + " -> " + st);
        return ResponseEntity.ok(ApiResponse.ok("Operator status updated", toOperatorDto(op)));
    }

    // ---------- COUPONS & OFFERS ----------
    @GetMapping("/api/public/coupons")
    public ResponseEntity<ApiResponse<List<CouponDto>>> publicCoupons() {
        OffsetDateTime now = OffsetDateTime.now();
        List<CouponDto> active = couponRepository.findByActiveTrueOrderByCreatedAtDesc().stream()
                .filter(c -> c.getValidUntil().isAfter(now) && c.getUsedCount() < c.getUsageLimit())
                .map(this::toCouponDto).toList();
        return ResponseEntity.ok(ApiResponse.ok(active));
    }

    @GetMapping("/api/public/coupons/validate")
    public ResponseEntity<ApiResponse<CouponValidationDto>> validateCoupon(
            @RequestParam String code,
            @RequestParam BigDecimal amount
    ) {
        Coupon c = couponRepository.findFirstByCodeIgnoreCase(code.trim()).orElse(null);
        OffsetDateTime now = OffsetDateTime.now();
        if (c == null || !c.isActive() || c.getValidUntil().isBefore(now) || c.getUsedCount() >= c.getUsageLimit()) {
            return ResponseEntity.ok(ApiResponse.ok(new CouponValidationDto(false, code, BigDecimal.ZERO, "Coupon is invalid or expired.")));
        }
        if (amount.compareTo(c.getMinOrderAmount()) < 0) {
            return ResponseEntity.ok(ApiResponse.ok(new CouponValidationDto(false, c.getCode(), BigDecimal.ZERO,
                    "Minimum fare of Rs. " + c.getMinOrderAmount() + " required.")));
        }
        BigDecimal disc = amount.multiply(BigDecimal.valueOf(c.getDiscountPercent()))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        if (disc.compareTo(c.getMaxDiscount()) > 0) disc = c.getMaxDiscount();
        return ResponseEntity.ok(ApiResponse.ok(new CouponValidationDto(true, c.getCode(), disc,
                "Saved Rs. " + disc + " with " + c.getCode())));
    }

    @GetMapping("/api/admin/coupons")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<CouponDto>>> listAdminCoupons() {
        return ResponseEntity.ok(ApiResponse.ok(couponRepository.findAllByOrderByCreatedAtDesc().stream().map(this::toCouponDto).toList()));
    }

    @PostMapping("/api/admin/coupons")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<ApiResponse<CouponDto>> createCoupon(@Valid @RequestBody CouponRequest req) {
        if (couponRepository.findFirstByCodeIgnoreCase(req.code().trim()).isPresent()) {
            throw new BusinessRuleException("Coupon code already exists: " + req.code());
        }
        Coupon c = new Coupon();
        c.setCode(req.code().trim().toUpperCase());
        c.setTitle(req.title().trim());
        c.setDescription(req.description());
        c.setDiscountPercent(req.discountPercent());
        c.setMaxDiscount(req.maxDiscount());
        c.setMinOrderAmount(req.minOrderAmount());
        c.setUsageLimit(req.usageLimit());
        c.setValidUntil(req.validUntil() != null ? req.validUntil() : OffsetDateTime.now().plusDays(180));
        c.setActive(req.active());
        c = couponRepository.save(c);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Coupon created", toCouponDto(c)));
    }

    @PatchMapping("/api/admin/coupons/{id}/toggle")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<ApiResponse<CouponDto>> toggleCoupon(@PathVariable UUID id) {
        Coupon c = couponRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Coupon not found."));
        c.setActive(!c.isActive());
        return ResponseEntity.ok(ApiResponse.ok("Coupon status updated", toCouponDto(couponRepository.save(c))));
    }

    // ---------- REVIEWS (VERIFIED PASSENGERS ONLY) ----------
    @GetMapping("/api/public/reviews")
    public ResponseEntity<ApiResponse<List<ReviewDto>>> publicReviews(@RequestParam(required = false) String operator) {
        List<Review> rows = (operator != null && !operator.isBlank())
                ? reviewRepository.findByOperatorNameIgnoreCaseAndStatusOrderByCreatedAtDesc(operator.trim(), "PUBLISHED")
                : reviewRepository.findByStatusOrderByCreatedAtDesc("PUBLISHED");
        return ResponseEntity.ok(ApiResponse.ok(rows.stream().map(this::toReviewDto).toList()));
    }

    @PostMapping("/api/reviews")
    @Transactional
    public ResponseEntity<ApiResponse<ReviewDto>> submitReview(
            @Valid @RequestBody ReviewRequest req,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        Booking booking = bookingRepository.findById(req.bookingId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found."));
        if (booking.getBookedByUser() == null || !booking.getBookedByUser().getId().equals(principal.getId())) {
            throw new AccessDeniedException("Only the passenger who booked this ticket can review it.");
        }
        if (!"CONFIRMED".equalsIgnoreCase(booking.getBookingStatus()) && !"COMPLETED".equalsIgnoreCase(booking.getBookingStatus())) {
            throw new BusinessRuleException("Only confirmed or completed journeys can be reviewed.");
        }
        if (reviewRepository.existsByBookingId(booking.getId())) {
            throw new BusinessRuleException("You have already reviewed this booking.");
        }
        User user = userRepository.findById(principal.getId()).orElseThrow();
        Review r = new Review();
        r.setBooking(booking);
        r.setTrip(booking.getTrip());
        r.setUser(user);
        r.setOperatorName(booking.getTrip().getBus().getOperatorName());
        r.setReviewerName(user.getFullName());
        r.setRating(req.rating());
        r.setComment(req.comment().trim());
        r = reviewRepository.save(r);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Review submitted", toReviewDto(r)));
    }

    @GetMapping("/api/admin/reviews")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<ReviewDto>>> listAdminReviews() {
        return ResponseEntity.ok(ApiResponse.ok(reviewRepository.findAllByOrderByCreatedAtDesc().stream().map(this::toReviewDto).toList()));
    }

    @PatchMapping("/api/admin/reviews/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<ApiResponse<ReviewDto>> moderateReview(@PathVariable UUID id, @RequestParam String status) {
        Review r = reviewRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Review not found."));
        r.setStatus(status.trim().toUpperCase());
        return ResponseEntity.ok(ApiResponse.ok("Review moderated", toReviewDto(reviewRepository.save(r))));
    }

    // ---------- REFUNDS WORKFLOW ----------
    @PostMapping("/api/refunds")
    @Transactional
    public ResponseEntity<ApiResponse<RefundDto>> requestRefund(
            @Valid @RequestBody RefundRequest req,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        Booking booking = bookingRepository.findById(req.bookingId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found."));
        if (booking.getBookedByUser() == null || !booking.getBookedByUser().getId().equals(principal.getId())) {
            throw new AccessDeniedException("Unauthorized refund request.");
        }
        if (!"CANCELLED".equalsIgnoreCase(booking.getBookingStatus())) {
            throw new BusinessRuleException("Cancel the booking first before requesting a refund.");
        }
        if (refundRepository.existsByBookingIdAndStatusIn(booking.getId(), List.of("REQUESTED", "APPROVED", "PROCESSED"))) {
            throw new BusinessRuleException("A refund request already exists for this booking.");
        }
        Payment pay = paymentRepository.findTopByBookingIdOrderByCreatedAtDesc(booking.getId()).orElse(null);
        Refund refund = new Refund();
        refund.setBooking(booking);
        refund.setPayment(pay);
        refund.setAmount(booking.getTotalAmount());
        refund.setReason(req.reason().trim());
        refund.setStatus("REQUESTED");
        refund = refundRepository.save(refund);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Refund request submitted", toRefundDto(refund)));
    }

    @GetMapping("/api/admin/refunds")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<List<RefundDto>>> listAdminRefunds() {
        return ResponseEntity.ok(ApiResponse.ok(refundRepository.findAllByOrderByCreatedAtDesc().stream().map(this::toRefundDto).toList()));
    }

    @PatchMapping("/api/admin/refunds/{id}/process")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    @Transactional
    public ResponseEntity<ApiResponse<RefundDto>> processRefund(
            @PathVariable UUID id,
            @Valid @RequestBody RefundProcessRequest req,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        Refund refund = refundRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Refund not found."));
        String st = req.status().trim().toUpperCase();
        refund.setStatus(st);
        refund.setGatewayRefundId(req.gatewayRefundId());
        refund.setProcessedBy(principal.getUsername());
        refund.setProcessedAt(OffsetDateTime.now());
        if ("PROCESSED".equals(st) && refund.getPayment() != null) {
            Payment p = refund.getPayment();
            p.setPaymentStatus("REFUNDED");
            p.setRefundedAt(OffsetDateTime.now());
            paymentRepository.save(p);
        }
        refund = refundRepository.save(refund);
        if (refund.getBooking().getBookedByUser() != null) {
            emailNotificationService.sendAndRecord(refund.getBooking().getBookedByUser(), refund.getBooking(),
                    "Refund " + st + " — " + refund.getBooking().getPnr(),
                    "Your refund of Rs. " + refund.getAmount() + " for PNR " + refund.getBooking().getPnr() + " is now " + st + ".");
        }
        return ResponseEntity.ok(ApiResponse.ok("Refund updated", toRefundDto(refund)));
    }

    private void applyOperatorRequest(TransitOperator op, OperatorRequest req) {
        op.setOperatorCode(req.operatorCode().trim().toUpperCase());
        op.setOperatorName(req.operatorName().trim());
        op.setOperatorCategory(req.operatorCategory().trim().toUpperCase());
        op.setStateName(req.stateName());
        op.setWebsiteUrl(req.websiteUrl());
        op.setLogoUrl(req.logoUrl());
        op.setRegistrationNumber(req.registrationNumber());
        op.setContactEmail(req.contactEmail());
        op.setContactPhone(req.contactPhone());
        op.setOfficeAddress(req.officeAddress());
        op.setCancellationPolicy(req.cancellationPolicy());
    }

    private OperatorAdminDto toOperatorDto(TransitOperator o) {
        return new OperatorAdminDto(o.getId(), o.getOperatorCode(), o.getOperatorName(), o.getOperatorCategory(),
                o.getStateName(), o.getWebsiteUrl(), o.getLogoUrl(), o.getRegistrationNumber(),
                o.getContactEmail(), o.getContactPhone(), o.getOfficeAddress(), o.getCancellationPolicy(),
                o.getDataSource(), o.getLicenseNote(), o.isVerified(), o.getVerificationStatus(), o.getCreatedAt());
    }

    private CouponDto toCouponDto(Coupon c) {
        return new CouponDto(c.getId(), c.getCode(), c.getTitle(), c.getDescription(), c.getDiscountPercent(),
                c.getMaxDiscount(), c.getMinOrderAmount(), c.getValidFrom(), c.getValidUntil(),
                c.getUsageLimit(), c.getUsedCount(), c.isActive());
    }

    private ReviewDto toReviewDto(Review r) {
        return new ReviewDto(r.getId(), r.getBooking().getId(), r.getOperatorName(), r.getReviewerName(),
                r.getRating(), r.getComment(), r.isVerifiedBooking(), r.getStatus(), r.getCreatedAt());
    }

    private RefundDto toRefundDto(Refund r) {
        return new RefundDto(r.getId(), r.getBooking().getId(), r.getBooking().getPnr(),
                r.getPayment() != null ? r.getPayment().getId() : null, r.getAmount(), r.getReason(),
                r.getStatus(), r.getGatewayRefundId(), r.getProcessedBy(), r.getProcessedAt(), r.getCreatedAt());
    }
}
