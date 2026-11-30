package com.busbuddy.service;

import com.busbuddy.dto.booking.BookingDtos.*;
import com.busbuddy.entity.*;
import com.busbuddy.exception.BusinessRuleException;
import com.busbuddy.exception.ResourceNotFoundException;
import com.busbuddy.exception.SeatConflictException;
import com.busbuddy.mapper.DtoMapper;
import com.busbuddy.repository.*;
import com.busbuddy.security.CustomUserDetails;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.*;

@Service
public class BookingService {

    private static final BigDecimal GST_RATE = new BigDecimal("0.05");
    private static final String PNR_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final SecureRandom random = new SecureRandom();

    private final BookingRepository bookingRepository;
    private final TripRepository tripRepository;
    private final SeatRepository seatRepository;
    private final BookingPassengerRepository bookingPassengerRepository;
    private final CustomerRepository customerRepository;
    private final UserRepository userRepository;
    private final PaymentRepository paymentRepository;
    private final NotificationRepository notificationRepository;
    private final CouponRepository couponRepository;
    private final EmailNotificationService emailNotificationService;
    private final AuditLogService auditLogService;
    private final DtoMapper mapper;

    public BookingService(
            BookingRepository bookingRepository,
            TripRepository tripRepository,
            SeatRepository seatRepository,
            BookingPassengerRepository bookingPassengerRepository,
            CustomerRepository customerRepository,
            UserRepository userRepository,
            PaymentRepository paymentRepository,
            NotificationRepository notificationRepository,
            CouponRepository couponRepository,
            EmailNotificationService emailNotificationService,
            AuditLogService auditLogService,
            DtoMapper mapper
    ) {
        this.bookingRepository = bookingRepository;
        this.tripRepository = tripRepository;
        this.seatRepository = seatRepository;
        this.bookingPassengerRepository = bookingPassengerRepository;
        this.customerRepository = customerRepository;
        this.userRepository = userRepository;
        this.paymentRepository = paymentRepository;
        this.notificationRepository = notificationRepository;
        this.couponRepository = couponRepository;
        this.emailNotificationService = emailNotificationService;
        this.auditLogService = auditLogService;
        this.mapper = mapper;
    }

    @Transactional
    public BookingDto createBooking(BookingRequest req, CustomUserDetails currentUser) {
        Trip trip = tripRepository.findByIdForUpdate(req.tripId())
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found."));

        if (!"SCHEDULED".equalsIgnoreCase(trip.getTripStatus()) && !"BOARDING".equalsIgnoreCase(trip.getTripStatus())) {
            throw new BusinessRuleException("Trip " + trip.getTripCode() + " is not open for booking (" + trip.getTripStatus() + ").");
        }

        List<UUID> seatIds = req.passengers().stream().map(PassengerRequest::seatId).distinct().toList();
        if (seatIds.size() != req.passengers().size()) {
            throw new BusinessRuleException("Duplicate seat selection detected in the same booking request.");
        }

        if (req.passengers().size() > trip.getAvailableSeats()) {
            throw new SeatConflictException("Insufficient seats available. Requested " + req.passengers().size()
                    + ", available " + trip.getAvailableSeats() + ".");
        }

        List<Seat> lockedSeats = seatRepository.findAllByTripIdAndIdInForUpdate(trip.getId(), seatIds);
        if (lockedSeats.size() != seatIds.size()) {
            throw new ResourceNotFoundException("One or more selected seats do not belong to this trip.");
        }

        if (bookingPassengerRepository.existsByTripIdAndSeatIdInAndIsActiveTrue(trip.getId(), seatIds)) {
            throw new SeatConflictException("One or more selected seats are already booked for this trip.");
        }

        Map<UUID, Seat> seatMap = new HashMap<>();
        BigDecimal baseFare = BigDecimal.ZERO;
        for (Seat seat : lockedSeats) {
            if (!"AVAILABLE".equalsIgnoreCase(seat.getStatus())) {
                throw new SeatConflictException("Seat " + seat.getSeatNumber() + " is no longer available.");
            }
            seatMap.put(seat.getId(), seat);
            baseFare = baseFare.add(seat.getFare());
        }

        Customer customer = resolveCustomer(req, currentUser);
        User actorUser = userRepository.findById(currentUser.getId()).orElse(null);

        String appliedCoupon = null;
        BigDecimal discountAmount = BigDecimal.ZERO;
        if (req.couponCode() != null && !req.couponCode().isBlank()) {
            Coupon coupon = couponRepository.findFirstByCodeIgnoreCase(req.couponCode().trim())
                    .orElseThrow(() -> new BusinessRuleException("Coupon code not found: " + req.couponCode()));
            OffsetDateTime now = OffsetDateTime.now();
            if (!coupon.isActive() || coupon.getValidUntil().isBefore(now) || coupon.getUsedCount() >= coupon.getUsageLimit()) {
                throw new BusinessRuleException("Coupon " + coupon.getCode() + " is expired or inactive.");
            }
            if (baseFare.compareTo(coupon.getMinOrderAmount()) < 0) {
                throw new BusinessRuleException("Minimum fare of Rs. " + coupon.getMinOrderAmount() + " required for coupon " + coupon.getCode());
            }
            discountAmount = baseFare.multiply(BigDecimal.valueOf(coupon.getDiscountPercent()))
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            if (discountAmount.compareTo(coupon.getMaxDiscount()) > 0) {
                discountAmount = coupon.getMaxDiscount();
            }
            appliedCoupon = coupon.getCode().toUpperCase();
            coupon.setUsedCount(coupon.getUsedCount() + 1);
            couponRepository.save(coupon);
        }

        BigDecimal discountedBase = baseFare.subtract(discountAmount).max(BigDecimal.ZERO);
        BigDecimal taxAmount = discountedBase.multiply(GST_RATE).setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalAmount = discountedBase.add(taxAmount);

        Booking booking = new Booking();
        booking.setPnr(generateUniquePnr());
        booking.setCustomer(customer);
        booking.setTrip(trip);
        booking.setBookedByUser(actorUser);
        booking.setBookingDate(OffsetDateTime.now());
        booking.setPassengerCount(req.passengers().size());
        booking.setBaseFare(baseFare);
        booking.setCouponCode(appliedCoupon);
        booking.setDiscountAmount(discountAmount);
        booking.setTaxAmount(taxAmount);
        booking.setTotalAmount(totalAmount);
        booking.setBookingStatus(req.autoConfirmDemoPayment() ? "CONFIRMED" : "PENDING");
        booking.setBoardingPoint(req.boardingPoint().trim());
        booking.setDroppingPoint(req.droppingPoint().trim());
        booking.setDemo(false);

        for (PassengerRequest pReq : req.passengers()) {
            Seat seat = seatMap.get(pReq.seatId());
            seat.setStatus("BOOKED");

            BookingPassenger bp = new BookingPassenger();
            bp.setBooking(booking);
            bp.setTrip(trip);
            bp.setSeat(seat);
            bp.setSeatNumber(seat.getSeatNumber());
            bp.setFullName(pReq.fullName().trim());
            bp.setAge(pReq.age());
            bp.setGender(pReq.gender().trim().toUpperCase());
            bp.setPhone(pReq.phone().trim());
            bp.setEmail(pReq.email().trim().toLowerCase());
            bp.setSeatFare(seat.getFare());
            bp.setActive(true);
            booking.getPassengers().add(bp);
        }

        trip.setAvailableSeats(trip.getAvailableSeats() - req.passengers().size());
        seatRepository.saveAll(lockedSeats);
        tripRepository.save(trip);
        booking = bookingRepository.save(booking);

        Payment payment = new Payment();
        payment.setBooking(booking);
        payment.setTransactionRef("BBPAY-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase());
        payment.setPaymentMode(req.paymentMode() != null && !req.paymentMode().isBlank()
                ? req.paymentMode().trim().toUpperCase() : "DEMO_UPI");
        payment.setAmount(totalAmount);
        payment.setCurrency("INR");
        payment.setDemo(true);
        if (req.autoConfirmDemoPayment()) {
            payment.setPaymentStatus("SUCCESS");
            payment.setPaidAt(OffsetDateTime.now());
        } else {
            payment.setPaymentStatus("PENDING");
        }
        payment = paymentRepository.save(payment);

        if (actorUser != null) {
            emailNotificationService.sendAndRecord(
                    actorUser,
                    booking,
                    "Booking " + booking.getBookingStatus() + " — " + booking.getPnr(),
                    "Your trip " + trip.getRoute().getSourceCity() + " to " + trip.getRoute().getDestinationCity()
                            + " for " + booking.getPassengerCount() + " seat(s) is " + booking.getBookingStatus()
                            + ". Total Amount: Rs. " + booking.getTotalAmount() + "."
            );
        }

        auditLogService.log("BOOKING_CREATED", "BOOKING", booking.getId().toString(),
                "PNR " + booking.getPnr() + " for trip " + trip.getTripCode() + " (" + booking.getPassengerCount() + " seats)");

        return mapper.toBookingDto(booking, payment);
    }

    @Transactional(readOnly = true)
    public BookingDto getBooking(UUID id, CustomUserDetails currentUser) {
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found."));
        verifyAccess(booking, currentUser);
        Payment payment = paymentRepository.findTopByBookingIdOrderByCreatedAtDesc(booking.getId()).orElse(null);
        return mapper.toBookingDto(booking, payment);
    }

    @Transactional(readOnly = true)
    public BookingDto getBookingByPnr(String pnr, CustomUserDetails currentUser) {
        Booking booking = bookingRepository.findByPnrIgnoreCase(pnr.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found for PNR: " + pnr));
        verifyAccess(booking, currentUser);
        Payment payment = paymentRepository.findTopByBookingIdOrderByCreatedAtDesc(booking.getId()).orElse(null);
        return mapper.toBookingDto(booking, payment);
    }

    @Transactional(readOnly = true)
    public List<BookingDto> getCustomerBookings(UUID customerId, CustomUserDetails currentUser) {
        if ("CUSTOMER".equalsIgnoreCase(currentUser.getRole())) {
            Customer own = customerRepository.findByUserId(currentUser.getId()).orElse(null);
            if (own == null || !own.getId().equals(customerId)) {
                throw new AccessDeniedException("You can only view your own bookings.");
            }
        }
        return bookingRepository.findByCustomerIdOrderByBookingDateDesc(customerId).stream()
                .map(b -> mapper.toBookingDto(b, paymentRepository.findTopByBookingIdOrderByCreatedAtDesc(b.getId()).orElse(null)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BookingDto> getMyBookings(CustomUserDetails currentUser) {
        Customer own = customerRepository.findByUserId(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Customer profile not found for current user."));
        return bookingRepository.findByCustomerIdOrderByBookingDateDesc(own.getId()).stream()
                .map(b -> mapper.toBookingDto(b, paymentRepository.findTopByBookingIdOrderByCreatedAtDesc(b.getId()).orElse(null)))
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<BookingDto> searchBookings(String q, String status, OffsetDateTime fromDate, OffsetDateTime toDate, Pageable pageable) {
        org.springframework.data.jpa.domain.Specification<Booking> spec = (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> preds = new ArrayList<>();
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim().toLowerCase() + "%";
                preds.add(cb.or(
                        cb.like(cb.lower(root.get("pnr")), like),
                        cb.like(cb.lower(root.get("customer").get("fullName")), like),
                        cb.like(cb.lower(root.get("customer").get("email")), like),
                        cb.like(cb.lower(root.get("trip").get("route").get("sourceCity")), like),
                        cb.like(cb.lower(root.get("trip").get("route").get("destinationCity")), like)
                ));
            }
            if (status != null && !status.isBlank()) {
                preds.add(cb.equal(root.get("bookingStatus"), status.trim().toUpperCase()));
            }
            if (fromDate != null) {
                preds.add(cb.greaterThanOrEqualTo(root.get("bookingDate"), fromDate));
            }
            if (toDate != null) {
                preds.add(cb.lessThanOrEqualTo(root.get("bookingDate"), toDate));
            }
            return cb.and(preds.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };
        return bookingRepository.findAll(spec, pageable)
                .map(b -> mapper.toBookingDto(b, paymentRepository.findTopByBookingIdOrderByCreatedAtDesc(b.getId()).orElse(null)));
    }

    @Transactional
    public BookingDto cancelBooking(UUID bookingId, CancelBookingRequest req, CustomUserDetails currentUser) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found."));
        verifyAccess(booking, currentUser);

        if ("CANCELLED".equalsIgnoreCase(booking.getBookingStatus())) {
            throw new BusinessRuleException("Booking is already cancelled.");
        }
        if ("COMPLETED".equalsIgnoreCase(booking.getBookingStatus())) {
            throw new BusinessRuleException("Completed bookings cannot be cancelled.");
        }

        Trip trip = tripRepository.findByIdForUpdate(booking.getTrip().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found."));

        List<Seat> seatsToRelease = new ArrayList<>();
        for (BookingPassenger bp : booking.getPassengers()) {
            if (bp.isActive()) {
                bp.setActive(false);
                Seat seat = bp.getSeat();
                seat.setStatus("AVAILABLE");
                seatsToRelease.add(seat);
            }
        }
        seatRepository.saveAll(seatsToRelease);

        trip.setAvailableSeats(Math.min(trip.getTotalSeats(), trip.getAvailableSeats() + seatsToRelease.size()));
        tripRepository.save(trip);

        booking.setBookingStatus("CANCELLED");
        booking.setCancelledAt(OffsetDateTime.now());
        booking.setCancellationReason(req != null && req.reason() != null && !req.reason().isBlank()
                ? req.reason().trim() : "Cancelled by user");
        booking = bookingRepository.save(booking);

        Payment payment = paymentRepository.findTopByBookingIdOrderByCreatedAtDesc(booking.getId()).orElse(null);
        if (payment != null && "SUCCESS".equalsIgnoreCase(payment.getPaymentStatus())) {
            payment.setPaymentStatus("REFUNDED");
            payment.setRefundedAt(OffsetDateTime.now());
            payment = paymentRepository.save(payment);
        }

        auditLogService.log("BOOKING_CANCELLED", "BOOKING", booking.getId().toString(),
                "Cancelled PNR " + booking.getPnr() + " (" + seatsToRelease.size() + " seats released)");
        return mapper.toBookingDto(booking, payment);
    }

    @Transactional
    public BookingDto updateBookingStatus(UUID bookingId, String status) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found."));
        String normalized = status.trim().toUpperCase();
        if ("CANCELLED".equals(normalized)) {
            throw new BusinessRuleException("Use the cancel endpoint to release seats properly.");
        }
        booking.setBookingStatus(normalized);
        booking = bookingRepository.save(booking);
        auditLogService.log("BOOKING_STATUS_UPDATED", "BOOKING", booking.getId().toString(),
                "PNR " + booking.getPnr() + " status changed to " + normalized);
        Payment payment = paymentRepository.findTopByBookingIdOrderByCreatedAtDesc(booking.getId()).orElse(null);
        return mapper.toBookingDto(booking, payment);
    }

    private Customer resolveCustomer(BookingRequest req, CustomUserDetails currentUser) {
        if (req.customerId() != null && ("ADMIN".equalsIgnoreCase(currentUser.getRole())
                || "STAFF".equalsIgnoreCase(currentUser.getRole()))) {
            return customerRepository.findById(req.customerId())
                    .orElseThrow(() -> new ResourceNotFoundException("Customer not found."));
        }
        return customerRepository.findByUserId(currentUser.getId())
                .orElseGet(() -> {
                    User user = userRepository.findById(currentUser.getId())
                            .orElseThrow(() -> new ResourceNotFoundException("User not found."));
                    Customer created = new Customer();
                    created.setUser(user);
                    created.setFullName(user.getFullName());
                    created.setEmail(user.getEmail());
                    created.setPhone(user.getPhone());
                    created.setStatus("ACTIVE");
                    return customerRepository.save(created);
                });
    }

    private void verifyAccess(Booking booking, CustomUserDetails currentUser) {
        if ("ADMIN".equalsIgnoreCase(currentUser.getRole()) || "STAFF".equalsIgnoreCase(currentUser.getRole())) {
            return;
        }
        UUID ownerUserId = booking.getCustomer().getUser() != null ? booking.getCustomer().getUser().getId() : null;
        if (!currentUser.getId().equals(ownerUserId)) {
            throw new AccessDeniedException("You are not authorized to access this booking.");
        }
    }

    private String generateUniquePnr() {
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder("BB");
            for (int i = 0; i < 8; i++) {
                sb.append(PNR_CHARS.charAt(random.nextInt(PNR_CHARS.length())));
            }
            String candidate = sb.toString();
            if (bookingRepository.findByPnrIgnoreCase(candidate).isEmpty()) {
                return candidate;
            }
        }
        return "BB" + System.currentTimeMillis();
    }
}
