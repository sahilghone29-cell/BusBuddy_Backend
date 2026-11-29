package com.busbuddy.controller;

import com.busbuddy.dto.ApiResponse;
import com.busbuddy.dto.route.RouteDtos.RouteDto;
import com.busbuddy.dto.trip.TripDtos.TripDto;
import com.busbuddy.service.RouteService;
import com.busbuddy.service.TripService;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/public")
public class PublicController {

    private final RouteService routeService;
    private final TripService tripService;

    public PublicController(RouteService routeService, TripService tripService) {
        this.routeService = routeService;
        this.tripService = tripService;
    }

    @GetMapping("/cities")
    public ResponseEntity<ApiResponse<List<String>>> getCities() {
        return ResponseEntity.ok(ApiResponse.ok(routeService.getAvailableCities()));
    }

    @GetMapping("/featured-routes")
    public ResponseEntity<ApiResponse<List<RouteDto>>> getFeaturedRoutes() {
        List<RouteDto> routes = routeService.listRoutes(null, PageRequest.of(0, 6)).getContent();
        return ResponseEntity.ok(ApiResponse.ok(routes));
    }

    @GetMapping("/featured-trips")
    public ResponseEntity<ApiResponse<List<TripDto>>> getFeaturedTrips() {
        List<TripDto> trips = tripService.searchTrips(
                null, null, null, 1, null, null, null, null, null, null, "departure"
        ).stream().limit(6).toList();
        return ResponseEntity.ok(ApiResponse.ok(trips));
    }

    @GetMapping("/health")
    public ResponseEntity<ApiResponse<Map<String, String>>> health() {
        return ResponseEntity.ok(ApiResponse.ok(Map.of("status", "UP", "service", "busbuddy-backend")));
    }
}
