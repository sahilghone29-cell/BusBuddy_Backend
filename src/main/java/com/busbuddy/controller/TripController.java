package com.busbuddy.controller;

import com.busbuddy.dto.ApiResponse;
import com.busbuddy.dto.trip.TripDtos.SeatDto;
import com.busbuddy.dto.trip.TripDtos.TripAvailabilityDto;
import com.busbuddy.dto.trip.TripDtos.TripDto;
import com.busbuddy.dto.trip.TripDtos.TripRequest;
import com.busbuddy.service.TripService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/trips")
public class TripController {

    private final TripService tripService;

    public TripController(TripService tripService) {
        this.tripService = tripService;
    }

    @GetMapping("/search")
    public ResponseEntity<ApiResponse<List<TripDto>>> searchTrips(
            @RequestParam(required = false) String source,
            @RequestParam(required = false) String destination,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "1") int passengers,
            @RequestParam(required = false) String acType,
            @RequestParam(required = false) String seatLayout,
            @RequestParam(required = false) String operator,
            @RequestParam(required = false) BigDecimal minFare,
            @RequestParam(required = false) BigDecimal maxFare,
            @RequestParam(required = false) String departureSlot,
            @RequestParam(defaultValue = "departure") String sortBy,
            @RequestParam(required = false) String dataSource,
            @RequestParam(defaultValue = "true") boolean includeExternal
    ) {
        List<TripDto> trips = tripService.searchTrips(
                source, destination, date, passengers, acType, seatLayout, operator,
                minFare, maxFare, departureSlot, sortBy, dataSource, includeExternal
        );
        return ResponseEntity.ok(ApiResponse.ok(trips));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<Page<TripDto>>> listAllTrips(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                tripService.adminListTrips(q, status, PageRequest.of(page, size, Sort.by("departureTime").ascending()))
        ));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<TripDto>> getTrip(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(tripService.getTrip(id)));
    }

    @GetMapping("/{id}/seats")
    public ResponseEntity<ApiResponse<List<SeatDto>>> getTripSeats(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(tripService.getTripSeats(id)));
    }

    @GetMapping("/{id}/availability")
    public ResponseEntity<ApiResponse<TripAvailabilityDto>> getTripAvailability(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(tripService.getTripAvailability(id)));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<TripDto>> createTrip(@Valid @RequestBody TripRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Trip scheduled successfully", tripService.createTrip(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<TripDto>> updateTrip(@PathVariable UUID id, @Valid @RequestBody TripRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Trip updated successfully", tripService.updateTrip(id, request)));
    }
}
