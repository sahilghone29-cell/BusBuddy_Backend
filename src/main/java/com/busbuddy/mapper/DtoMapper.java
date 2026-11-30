package com.busbuddy.mapper;

import com.busbuddy.dto.booking.BookingDtos.*;
import com.busbuddy.dto.bus.BusDtos.BusDto;
import com.busbuddy.dto.customer.CustomerDtos.CustomerDto;
import com.busbuddy.dto.dashboard.DashboardDtos.AuditLogDto;
import com.busbuddy.dto.payment.PaymentDtos.PaymentDto;
import com.busbuddy.dto.route.RouteDtos.RouteDto;
import com.busbuddy.dto.route.RouteDtos.RouteStopDto;
import com.busbuddy.dto.trip.TripDtos.SeatDto;
import com.busbuddy.dto.trip.TripDtos.TripDto;
import com.busbuddy.entity.*;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;

@Component
public class DtoMapper {

    public List<String> splitCsv(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    public BusDto toBusDto(Bus bus) {
        return new BusDto(
                bus.getId(),
                bus.getBusCode(),
                bus.getRegistrationNumber(),
                bus.getOperatorName(),
                bus.getBusName(),
                bus.getBusType(),
                bus.getAcType(),
                bus.getSeatLayoutType(),
                bus.getSeatingCapacity(),
                splitCsv(bus.getAmenities()),
                bus.getOperationalStatus(),
                bus.isDemo(),
                bus.getCreatedAt(),
                bus.getDataSource(),
                bus.getOperatorCategory(),
                bus.getStateName(),
                bus.getSourceAttribution()
        );
    }

    public RouteStopDto toRouteStopDto(RouteStop stop) {
        return new RouteStopDto(
                stop.getId(),
                stop.getStopOrder(),
                stop.getStopName(),
                stop.getCityName(),
                stop.getLatitude(),
                stop.getLongitude(),
                stop.getArrivalOffsetMinutes(),
                stop.isBoardingPoint(),
                stop.isDroppingPoint()
        );
    }

    public RouteDto toRouteDto(Route route) {
        List<RouteStopDto> stopDtos = route.getStops() == null
                ? List.of()
                : route.getStops().stream().map(this::toRouteStopDto).toList();
        return new RouteDto(
                route.getId(),
                route.getRouteCode(),
                route.getSourceCity(),
                route.getDestinationCity(),
                route.getSourceLat(),
                route.getSourceLng(),
                route.getDestLat(),
                route.getDestLng(),
                route.getDistanceKm(),
                route.getEstimatedDurationMinutes(),
                route.getStatus(),
                route.isDemo(),
                stopDtos,
                route.getDataSource(),
                route.getStateName(),
                route.getSourceAttribution()
        );
    }

    public TripDto toTripDto(Trip trip) {
        long durationMinutes = Duration.between(trip.getDepartureTime(), trip.getArrivalTime()).toMinutes();
        return new TripDto(
                trip.getId(),
                trip.getTripCode(),
                toBusDto(trip.getBus()),
                toRouteDto(trip.getRoute()),
                trip.getDepartureTime(),
                trip.getArrivalTime(),
                durationMinutes,
                splitCsv(trip.getBoardingPoints()),
                splitCsv(trip.getDroppingPoints()),
                trip.getFare(),
                trip.getTotalSeats(),
                trip.getAvailableSeats(),
                trip.getTripStatus(),
                trip.isDemo(),
                trip.getDataSource(),
                trip.getSourceType(),
                trip.getFareStatus(),
                trip.getExternalBookingUrl(),
                trip.getSourceAttribution(),
                null,
                "LIVE_EXTERNAL".equalsIgnoreCase(trip.getSourceType())
        );
    }

    public SeatDto toSeatDto(Seat seat) {
        return new SeatDto(
                seat.getId(),
                seat.getSeatNumber(),
                seat.getSeatType(),
                seat.getDeck(),
                seat.getRowNo(),
                seat.getColNo(),
                seat.isWindow(),
                seat.getFare(),
                seat.getStatus()
        );
    }

    public CustomerDto toCustomerDto(Customer customer, long totalBookings) {
        return new CustomerDto(
                customer.getId(),
                customer.getUser() != null ? customer.getUser().getId() : null,
                customer.getFullName(),
                customer.getEmail(),
                customer.getPhone(),
                customer.getAge(),
                customer.getGender(),
                customer.getCity(),
                customer.getStatus(),
                customer.isDemo(),
                totalBookings,
                customer.getCreatedAt()
        );
    }

    public BookingDto toBookingDto(Booking booking, Payment payment) {
        List<BookingPassengerDto> passengerDtos = booking.getPassengers().stream()
                .map(p -> new BookingPassengerDto(
                        p.getId(),
                        p.getSeat().getId(),
                        p.getSeatNumber(),
                        p.getFullName(),
                        p.getAge(),
                        p.getGender(),
                        p.getPhone(),
                        p.getEmail(),
                        p.getSeatFare(),
                        p.isActive()
                ))
                .toList();

        PaymentSummaryDto paymentSummary = payment == null ? null : new PaymentSummaryDto(
                payment.getId(),
                payment.getTransactionRef(),
                payment.getPaymentMode(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getPaymentStatus(),
                payment.isDemo(),
                payment.getPaidAt(),
                payment.getRefundedAt()
        );

        return new BookingDto(
                booking.getId(),
                booking.getPnr(),
                booking.getCustomer().getId(),
                booking.getCustomer().getFullName(),
                booking.getCustomer().getEmail(),
                booking.getCustomer().getPhone(),
                booking.getTrip().getId(),
                booking.getTrip().getTripCode(),
                booking.getTrip().getBus().getOperatorName(),
                booking.getTrip().getBus().getBusName(),
                booking.getTrip().getBus().getBusType(),
                booking.getTrip().getRoute().getSourceCity(),
                booking.getTrip().getRoute().getDestinationCity(),
                booking.getTrip().getDepartureTime(),
                booking.getTrip().getArrivalTime(),
                booking.getBookingDate(),
                booking.getPassengerCount(),
                booking.getBaseFare(),
                booking.getTaxAmount(),
                booking.getTotalAmount(),
                booking.getCouponCode(),
                booking.getDiscountAmount(),
                booking.getBookingStatus(),
                booking.getBoardingPoint(),
                booking.getDroppingPoint(),
                booking.getCancellationReason(),
                booking.getCancelledAt(),
                booking.isDemo(),
                passengerDtos,
                paymentSummary
        );
    }

    public PaymentDto toPaymentDto(Payment payment) {
        return new PaymentDto(
                payment.getId(),
                payment.getBooking().getId(),
                payment.getBooking().getPnr(),
                payment.getTransactionRef(),
                payment.getPaymentMode(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getPaymentStatus(),
                payment.isDemo(),
                payment.getUtrReference(),
                payment.getGatewayOrderId(),
                payment.getPaymentMethodDetail(),
                payment.getPaidAt(),
                payment.getRefundedAt(),
                payment.getCreatedAt()
        );
    }

    public AuditLogDto toAuditLogDto(AuditLog log) {
        return new AuditLogDto(
                log.getId(),
                log.getActorEmail(),
                log.getActorRole(),
                log.getAction(),
                log.getEntityType(),
                log.getEntityId(),
                log.getDetails(),
                log.getCreatedAt()
        );
    }
}
