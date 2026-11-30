package com.busbuddy.dto.route;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public class RouteDtos {

    public record RouteStopRequest(
            @NotNull Integer stopOrder,
            @NotBlank String stopName,
            @NotBlank String cityName,
            @NotNull Double latitude,
            @NotNull Double longitude,
            @NotNull @Min(0) Integer arrivalOffsetMinutes,
            boolean boardingPoint,
            boolean droppingPoint
    ) {}

    public record RouteRequest(
            @NotBlank(message = "Route code is required")
            String routeCode,

            @NotBlank(message = "Source city is required")
            String sourceCity,

            @NotBlank(message = "Destination city is required")
            String destinationCity,

            @NotNull Double sourceLat,
            @NotNull Double sourceLng,
            @NotNull Double destLat,
            @NotNull Double destLng,

            @NotNull @Min(1) Integer distanceKm,
            @NotNull @Min(10) Integer estimatedDurationMinutes,

            String status,
            @Valid List<RouteStopRequest> stops
    ) {}

    public record RouteStopDto(
            UUID id,
            Integer stopOrder,
            String stopName,
            String cityName,
            Double latitude,
            Double longitude,
            Integer arrivalOffsetMinutes,
            boolean boardingPoint,
            boolean droppingPoint
    ) {}

    public record RouteDto(
            UUID id,
            String routeCode,
            String sourceCity,
            String destinationCity,
            Double sourceLat,
            Double sourceLng,
            Double destLat,
            Double destLng,
            Integer distanceKm,
            Integer estimatedDurationMinutes,
            String status,
            boolean demo,
            List<RouteStopDto> stops,
            String dataSource,
            String stateName,
            String sourceAttribution
    ) {}
}
