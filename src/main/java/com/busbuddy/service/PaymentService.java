package com.busbuddy.service;

import com.busbuddy.dto.payment.PaymentDtos.*;
import com.busbuddy.entity.Booking;
import com.busbuddy.entity.Payment;
import com.busbuddy.exception.BusinessRuleException;
import com.busbuddy.exception.ResourceNotFoundException;
import com.busbuddy.mapper.DtoMapper;
import com.busbuddy.repository.BookingRepository;
import com.busbuddy.repository.PaymentRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final AuditLogService auditLogService;
    private final EmailNotificationService emailNotificationService;
    private final DtoMapper mapper;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    private final String paymentModeConfig;
    private final String razorpayKeyId;
    private final String razorpaySecret;
    private final String razorpayWebhookSecret;
    private final boolean manualUpiEnabled;
    private final String manualUpiId;
    private final String manualUpiName;

    public PaymentService(
            PaymentRepository paymentRepository,
            BookingRepository bookingRepository,
            AuditLogService auditLogService,
            EmailNotificationService emailNotificationService,
            DtoMapper mapper,
            ObjectMapper objectMapper,
            @Value("${app.payment.mode:DEMO}") String paymentModeConfig,
            @Value("${app.payment.razorpay-key-id:}") String razorpayKeyId,
            @Value("${app.payment.razorpay-key-secret:}") String razorpaySecret,
            @Value("${app.payment.razorpay-webhook-secret:}") String razorpayWebhookSecret,
            @Value("${app.payment.manual-upi-enabled:true}") boolean manualUpiEnabled,
            @Value("${app.payment.manual-upi-id:sahilghone29-1@oksbi}") String manualUpiId,
            @Value("${app.payment.manual-upi-name:Sahil Ghone}") String manualUpiName
    ) {
        this.paymentRepository = paymentRepository;
        this.bookingRepository = bookingRepository;
        this.auditLogService = auditLogService;
        this.emailNotificationService = emailNotificationService;
        this.mapper = mapper;
        this.objectMapper = objectMapper;
        this.paymentModeConfig = paymentModeConfig;
        this.razorpayKeyId = razorpayKeyId;
        this.razorpaySecret = razorpaySecret;
        this.razorpayWebhookSecret = razorpayWebhookSecret;
        this.manualUpiEnabled = manualUpiEnabled;
        this.manualUpiId = manualUpiId;
        this.manualUpiName = manualUpiName;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    public PaymentConfigDto getPublicConfig() {
        return new PaymentConfigDto(
                isRazorpayConfigured(),
                isRazorpayConfigured() ? razorpayKeyId : "",
                paymentModeConfig,
                manualUpiEnabled,
                manualUpiEnabled ? manualUpiId : "",
                manualUpiEnabled ? manualUpiName : ""
        );
    }

    public boolean isRazorpayConfigured() {
        return razorpayKeyId != null && !razorpayKeyId.isBlank()
                && razorpaySecret != null && !razorpaySecret.isBlank();
    }

    @Transactional
    public RazorpayOrderResponse createRazorpayOrder(UUID bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found."));

        if ("CANCELLED".equalsIgnoreCase(booking.getBookingStatus())) {
            throw new BusinessRuleException("Cannot pay for a cancelled booking.");
        }

        long amountPaise = booking.getTotalAmount().multiply(BigDecimal.valueOf(100)).longValueExact();
        if (!isRazorpayConfigured()) {
            return new RazorpayOrderResponse(
                    false, "", "", amountPaise, "INR", booking.getPnr(),
                    "Razorpay credentials (RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET) are not configured on backend."
            );
        }

        try {
            String auth = Base64.getEncoder().encodeToString((razorpayKeyId + ":" + razorpaySecret).getBytes(StandardCharsets.UTF_8));
            String payload = objectMapper.writeValueAsString(Map.of(
                    "amount", amountPaise,
                    "currency", "INR",
                    "receipt", booking.getPnr(),
                    "notes", Map.of("bookingId", booking.getId().toString())
            ));

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.razorpay.com/v1/orders"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Basic " + auth)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();

            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new BusinessRuleException("Razorpay Order API rejected request (HTTP " + resp.statusCode() + ").");
            }

            JsonNode node = objectMapper.readTree(resp.body());
            String orderId = node.path("id").asText();

            Payment payment = findOrCreatePayment(booking);
            payment.setPaymentMode("RAZORPAY");
            payment.setGatewayOrderId(orderId);
            payment.setPaymentStatus("PENDING");
            payment.setDemo(false);
            paymentRepository.save(payment);

            return new RazorpayOrderResponse(true, razorpayKeyId, orderId, amountPaise, "INR", booking.getPnr(), "Order created");
        } catch (BusinessRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessRuleException("Unable to create Razorpay order: " + ex.getMessage());
        }
    }

    @Transactional
    public PaymentDto submitManualUpi(ManualUpiSubmitRequest req) {
        if (!manualUpiEnabled) {
            throw new BusinessRuleException("Manual UPI option is currently disabled.");
        }
        Booking booking = bookingRepository.findByIdForUpdate(req.bookingId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found."));

        if ("CANCELLED".equalsIgnoreCase(booking.getBookingStatus())) {
            throw new BusinessRuleException("Cannot submit payment for a cancelled booking.");
        }

        Payment payment = findOrCreatePayment(booking);
        payment.setPaymentMode("MANUAL_UPI");
        payment.setUtrReference(req.utrReference().trim());
        payment.setPaymentStatus("PENDING_VERIFICATION");
        payment.setDemo(false);
        payment.setPaymentMethodDetail("Manual UPI (" + manualUpiId + ")");
        booking.setBookingStatus("PENDING_VERIFICATION");

        bookingRepository.save(booking);
        payment = paymentRepository.save(payment);

        if (booking.getBookedByUser() != null) {
            emailNotificationService.sendAndRecord(
                    booking.getBookedByUser(),
                    booking,
                    "Manual UPI Submitted — " + booking.getPnr(),
                    "Your UTR reference (" + payment.getUtrReference() + ") for PNR " + booking.getPnr()
                            + " has been recorded. Your booking stays PENDING_VERIFICATION until verified by the operator."
            );
        }

        auditLogService.log("MANUAL_UPI_SUBMITTED", "PAYMENT", payment.getId().toString(),
                "PNR " + booking.getPnr() + " awaiting verification (UTR submitted)");
        return mapper.toPaymentDto(payment);
    }

    @Transactional
    public PaymentDto verifyManualPayment(UUID paymentId, ManualVerifyRequest req, String verifierEmail) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found."));
        Booking booking = bookingRepository.findByIdForUpdate(payment.getBooking().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found."));

        if (req.approved()) {
            payment.setPaymentStatus("SUCCESS");
            payment.setPaidAt(OffsetDateTime.now());
            booking.setBookingStatus("CONFIRMED");
            if (booking.getBookedByUser() != null) {
                emailNotificationService.sendAndRecord(booking.getBookedByUser(), booking,
                        "Payment Verified & Ticket Confirmed — " + booking.getPnr(),
                        "Your payment for PNR " + booking.getPnr() + " was verified. Your ticket is CONFIRMED.");
            }
        } else {
            payment.setPaymentStatus("FAILED");
            booking.setBookingStatus("PENDING");
        }

        bookingRepository.save(booking);
        payment = paymentRepository.save(payment);
        auditLogService.log("MANUAL_PAYMENT_REVIEWED", "PAYMENT", payment.getId().toString(),
                "PNR " + booking.getPnr() + " marked " + payment.getPaymentStatus() + " by " + verifierEmail);
        return mapper.toPaymentDto(payment);
    }

    @Transactional
    public PaymentDto processPayment(PaymentRequest req) {
        Booking booking = bookingRepository.findByIdForUpdate(req.bookingId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found."));

        if ("CANCELLED".equalsIgnoreCase(booking.getBookingStatus())) {
            throw new BusinessRuleException("Cannot pay for a cancelled booking.");
        }

        Payment payment = findOrCreatePayment(booking);
        String mode = req.paymentMode().trim().toUpperCase();
        payment.setPaymentMode(mode);
        payment.setPaymentMethodDetail(req.paymentMethodDetail());

        if ("RAZORPAY".equals(mode) || "RAZORPAY_SANDBOX".equals(mode)) {
            if (!isRazorpayConfigured()) {
                throw new BusinessRuleException("Razorpay credentials are not configured on backend. Configure RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET.");
            }
            if (!verifyHmac(req.gatewayOrderId() + "|" + req.gatewayPaymentId(), req.gatewaySignature(), razorpaySecret)) {
                payment.setPaymentStatus("FAILED");
                paymentRepository.save(payment);
                throw new BusinessRuleException("Payment signature verification failed server-side.");
            }
            payment.setDemo(false);
            payment.setGatewayOrderId(req.gatewayOrderId());
            payment.setGatewayPaymentId(req.gatewayPaymentId());
            payment.setGatewaySignature(req.gatewaySignature());
            payment.setPaymentStatus("SUCCESS");
            payment.setPaidAt(OffsetDateTime.now());
            booking.setBookingStatus("CONFIRMED");
        } else if ("MANUAL_UPI".equals(mode)) {
            if (req.utrReference() == null || req.utrReference().trim().length() < 6) {
                throw new BusinessRuleException("Valid UTR / UPI reference number is required.");
            }
            payment.setDemo(false);
            payment.setUtrReference(req.utrReference().trim());
            payment.setPaymentStatus("PENDING_VERIFICATION");
            booking.setBookingStatus("PENDING_VERIFICATION");
        } else {
            if (!"DEMO".equalsIgnoreCase(paymentModeConfig) && !"CASH_COUNTER".equals(mode)) {
                throw new BusinessRuleException("Demo payment mode is disabled in LIVE configuration.");
            }
            payment.setDemo(!"CASH_COUNTER".equals(mode));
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

        if ("CONFIRMED".equals(booking.getBookingStatus()) && booking.getBookedByUser() != null) {
            emailNotificationService.sendAndRecord(
                    booking.getBookedByUser(), booking,
                    "Payment Receipt & Confirmed Ticket — " + booking.getPnr(),
                    "Payment of Rs. " + payment.getAmount() + " succeeded via " + mode + ". Booking PNR: " + booking.getPnr()
            );
        }

        auditLogService.log("PAYMENT_PROCESSED", "PAYMENT", payment.getId().toString(),
                "PNR " + booking.getPnr() + " payment " + payment.getPaymentStatus() + " via " + mode + " (" + paymentModeConfig + ")");

        return mapper.toPaymentDto(payment);
    }

    @Transactional
    public void handleRazorpayWebhook(String rawPayload, String signatureHeader) {
        if (razorpayWebhookSecret == null || razorpayWebhookSecret.isBlank()) {
            throw new BusinessRuleException("RAZORPAY_WEBHOOK_SECRET is not configured.");
        }
        if (!verifyHmac(rawPayload, signatureHeader, razorpayWebhookSecret)) {
            throw new BusinessRuleException("Invalid Razorpay webhook signature.");
        }
        try {
            JsonNode root = objectMapper.readTree(rawPayload);
            String event = root.path("event").asText();
            JsonNode entity = root.path("payload").path("payment").path("entity");
            String orderId = entity.path("order_id").asText(null);
            String paymentId = entity.path("id").asText(null);
            String method = entity.path("method").asText(null);
            if (orderId == null) return;

            paymentRepository.findFirstByGatewayOrderId(orderId).ifPresent(payment -> {
                Booking booking = bookingRepository.findByIdForUpdate(payment.getBooking().getId()).orElse(null);
                if (booking == null) return;
                payment.setGatewayPaymentId(paymentId);
                payment.setPaymentMethodDetail(method);
                if ("payment.captured".equalsIgnoreCase(event)) {
                    payment.setPaymentStatus("SUCCESS");
                    payment.setPaidAt(OffsetDateTime.now());
                    booking.setBookingStatus("CONFIRMED");
                } else if ("payment.failed".equalsIgnoreCase(event)) {
                    payment.setPaymentStatus("FAILED");
                }
                bookingRepository.save(booking);
                paymentRepository.save(payment);
            });
        } catch (BusinessRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessRuleException("Failed to process webhook payload: " + ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public PaymentDto getPayment(UUID id) {
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found."));
        return mapper.toPaymentDto(payment);
    }

    private Payment findOrCreatePayment(Booking booking) {
        return paymentRepository.findTopByBookingIdOrderByCreatedAtDesc(booking.getId())
                .orElseGet(() -> {
                    Payment p = new Payment();
                    p.setBooking(booking);
                    p.setTransactionRef("BBPAY-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase());
                    p.setAmount(booking.getTotalAmount());
                    p.setCurrency("INR");
                    return p;
                });
    }

    private boolean verifyHmac(String data, String signature, String secret) {
        if (data == null || signature == null || secret == null || secret.isBlank()) return false;
        try {
            Mac sha256Hmac = Mac.getInstance("HmacSHA256");
            SecretKeySpec secretKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            sha256Hmac.init(secretKey);
            byte[] hash = sha256Hmac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash).equalsIgnoreCase(signature);
        } catch (Exception e) {
            return false;
        }
    }
}
