package com.busbuddy.controller;

import com.busbuddy.dto.ApiResponse;
import com.busbuddy.dto.booking.BookingDtos.BookingDto;
import com.busbuddy.dto.booking.BookingDtos.BookingStatusUpdateRequest;
import com.busbuddy.service.BookingService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/staff")
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
public class StaffController {

    private final BookingService bookingService;

    public StaffController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @GetMapping("/bookings")
    public ResponseEntity<ApiResponse<Page<BookingDto>>> listStaffBookings(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                bookingService.searchBookings(q, status, null, null,
                        PageRequest.of(page, size, Sort.by("bookingDate").descending()))
        ));
    }

    @PatchMapping("/bookings/{id}/status")
    public ResponseEntity<ApiResponse<BookingDto>> updatePermittedStatus(
            @PathVariable UUID id,
            @Valid @RequestBody BookingStatusUpdateRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Booking status updated by staff",
                bookingService.updateBookingStatus(id, request.status())));
    }
}
