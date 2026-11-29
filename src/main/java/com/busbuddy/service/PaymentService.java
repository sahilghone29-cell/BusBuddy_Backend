package com.busbuddy.service;

import com.busbuddy.dto.payment.PaymentDtos.PaymentDto;
import com.busbuddy.dto.payment.PaymentDtos.PaymentRequest;
import com.busbuddy.entity.Booking;
import com.busbuddy.entity.Payment;
import com.busbuddy.exception.BusinessRuleException;
import com.busbuddy.exception.ResourceNotFoundException;
import com.busbuddy.mapper.DtoMapper;
import com.busbuddy.repository.BookingRepository;
import com.busbuddy.repository.PaymentRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final AuditLogService auditLogService;
    private final DtoMapper mapper;
    private final String paymentModeConfig;
    private final String razorpaySecret;

    public PaymentService(
            PaymentRepository paymentRepository,
            BookingRepository bookingRepository,
            AuditLogService auditLogService,
            DtoMapper mapper,
            @Value("${app.payment.mode:DEMO}") String paymentModeConfig,
            @Value("${app.payment.razorpay-key-secret:}") String razorpaySecret
    ) {
        this.paymentRepository = paymentRepository;
        this.bookingRepository = bookingRepository;
        this.auditLogService = auditLogService;
        this.mapper = mapper;
        this.paymentModeConfig = paymentModeConfig;
        this.razorpaySecret = razorpaySecret;
    }

    @Transactional
    public PaymentDto processPayment(PaymentRequest req) {
        Booking booking = bookingRepository.findByIdForUpdate(req.bookingId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found."));

        if ("CANCELLED".equalsIgnoreCase(booking.getBookingStatus())) {
            throw new BusinessRuleException("Cannot pay for a cancelled booking.");
        }

        Payment payment = paymentRepository.findTopByBookingIdOrderByCreatedAtDesc(booking.getId())
                .orElseGet(() -> {
                    Payment p = new Payment();
                    p.setBooking(booking);
                    p.setTransactionRef("BBPAY-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase());
                    p.setAmount(booking.getTotalAmount());
                    p.setCurrency("INR");
                    return p;
                });

        String mode = req.paymentMode().trim().toUpperCase();
        payment.setPaymentMode(mode);

        if ("RAZORPAY_SANDBOX".equals(mode)) {
            if (razorpaySecret == null || razorpaySecret.isBlank()) {
                throw new BusinessRuleException("Razorpay sandbox secret is not configured on backend. Use Demo Payment mode.");
            }
            if (!verifyRazorpaySignature(req.gatewayOrderId(), req.gatewayPaymentId(), req.gatewaySignature())) {
                payment.setPaymentStatus("FAILED");
                paymentRepository.save(payment);
                throw new BusinessRuleException("Payment signature verification failed server-side.");
            }
            payment.setDemo(false);
            payment.setGatewaySignature(req.gatewaySignature());
            payment.setPaymentStatus("SUCCESS");
            payment.setPaidAt(OffsetDateTime.now());
            booking.setBookingStatus("CONFIRMED");
        } else {
            payment.setDemo(true);
            if (req.simulateFailure()) {
                payment.setPaymentStatus("FAILED");
            } else {
                payment.setPaymentStatus("SUCCESS");
                payment.setPaidAt(OffsetDateTime.now());
                booking.setBookingStatus("CONFIRMED");
            }
        }

        bookingRepository.save(booking);
        payment = paymentRepository.save(payment);

        auditLogService.log("PAYMENT_PROCESSED", "PAYMENT", payment.getId().toString(),
                "PNR " + booking.getPnr() + " payment " + payment.getPaymentStatus() + " via " + mode + " (" + paymentModeConfig + ")");

        return mapper.toPaymentDto(payment);
    }

    @Transactional(readOnly = true)
    public PaymentDto getPayment(UUID id) {
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found."));
        return mapper.toPaymentDto(payment);
    }

    private boolean verifyRazorpaySignature(String orderId, String paymentId, String signature) {
        if (orderId == null || paymentId == null || signature == null) return false;
        try {
            Mac sha256Hmac = Mac.getInstance("HmacSHA256");
            SecretKeySpec secretKey = new SecretKeySpec(razorpaySecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            sha256Hmac.init(secretKey);
            byte[] hash = sha256Hmac.doFinal((orderId + "|" + paymentId).getBytes(StandardCharsets.UTF_8));
            String expected = HexFormat.of().formatHex(hash);
            return expected.equalsIgnoreCase(signature);
        } catch (Exception e) {
            return false;
        }
    }
}
