package com.busbuddy.controller;

import com.busbuddy.dto.ApiResponse;
import com.busbuddy.dto.route.RouteDtos.RouteDto;
import com.busbuddy.dto.route.RouteDtos.RouteRequest;
import com.busbuddy.service.RouteService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/routes")
public class RouteController {

    private final RouteService routeService;

    public RouteController(RouteService routeService) {
        this.routeService = routeService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<RouteDto>>> listRoutes(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                routeService.listRoutes(q, PageRequest.of(page, size, Sort.by("routeCode").ascending()))
        ));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<RouteDto>> getRoute(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(routeService.getRoute(id)));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<RouteDto>> createRoute(@Valid @RequestBody RouteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Route created successfully", routeService.createRoute(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<RouteDto>> updateRoute(@PathVariable UUID id, @Valid @RequestBody RouteRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Route updated successfully", routeService.updateRoute(id, request)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteRoute(@PathVariable UUID id) {
        routeService.deleteRoute(id);
        return ResponseEntity.ok(ApiResponse.ok("Route deleted successfully", null));
    }
}
