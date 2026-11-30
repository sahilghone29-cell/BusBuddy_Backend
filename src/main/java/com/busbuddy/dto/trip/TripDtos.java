package com.busbuddy.dto.trip;

import com.busbuddy.dto.bus.BusDtos.BusDto;
import com.busbuddy.dto.route.RouteDtos.RouteDto;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public class TripDtos {

    public record TripRequest(
            @NotBlank(message = "Trip code is required")
            String tripCode,

            @NotNull(message = "Bus is required")
            UUID busId,

            @NotNull(message = "Route is required")
            UUID routeId,

            @NotNull(message = "Departure time is required")
            OffsetDateTime departureTime,

            @NotNull(message = "Arrival time is required")
            OffsetDateTime arrivalTime,

            @NotBlank(message = "Boarding points are required")
            String boardingPoints,

            @NotBlank(message = "Dropping points are required")
            String droppingPoints,

            @NotNull(message = "Fare is required")
            @DecimalMin("50.00")
            BigDecimal fare,

            String tripStatus
    ) {}

    public record SeatDto(
            UUID id,
            String seatNumber,
            String seatType,
            String deck,
            Integer rowNo,
            Integer colNo,
            boolean windowSeat,
            BigDecimal fare,
            String status
    ) {}

    public record TripDto(
            UUID id,
            String tripCode,
            BusDto bus,
            RouteDto route,
            OffsetDateTime departureTime,
            OffsetDateTime arrivalTime,
            long durationMinutes,
            List<String> boardingPoints,
            List<String> droppingPoints,
            BigDecimal fare,
            Integer totalSeats,
            Integer availableSeats,
            String tripStatus,
            boolean demo,
            String dataSource,
            String sourceType,
            String fareStatus,
            String externalBookingUrl,
            String sourceAttribution,
            String priceNote,
            boolean external
    ) {}

    public record TripAvailabilityDto(
            UUID tripId,
            String tripCode,
            Integer totalSeats,
            Integer availableSeats,
            Integer bookedSeats,
            OffsetDateTime checkedAt
    ) {}
}
