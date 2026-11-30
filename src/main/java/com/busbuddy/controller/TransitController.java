package com.busbuddy.controller;

import com.busbuddy.dto.ApiResponse;
import com.busbuddy.dto.transit.TransitDtos.*;
import com.busbuddy.repository.IndianCityRepository;
import com.busbuddy.repository.TransitOperatorRepository;
import com.busbuddy.service.GtfsImportService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class TransitController {

    private final IndianCityRepository indianCityRepository;
    private final TransitOperatorRepository transitOperatorRepository;
    private final GtfsImportService gtfsImportService;

    public TransitController(
            IndianCityRepository indianCityRepository,
            TransitOperatorRepository transitOperatorRepository,
            GtfsImportService gtfsImportService
    ) {
        this.indianCityRepository = indianCityRepository;
        this.transitOperatorRepository = transitOperatorRepository;
        this.gtfsImportService = gtfsImportService;
    }

    @GetMapping("/api/public/cities/directory")
    public ResponseEntity<ApiResponse<List<IndianCityDto>>> getAllIndiaCitiesDirectory(
            @RequestParam(required = false) String state
    ) {
        var entities = (state != null && !state.isBlank())
                ? indianCityRepository.findByStateNameIgnoreCaseOrderByCityNameAsc(state.trim())
                : indianCityRepository.findAllByOrderByCityNameAsc();
        List<IndianCityDto> result = entities.stream()
                .map(c -> new IndianCityDto(
                        c.getId(), c.getCityName(), c.getStateName(),
                        c.getCitySlug(), c.getLatitude(), c.getLongitude(), c.isMajorHub()))
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(result));
    }

    @GetMapping("/api/public/operators")
    public ResponseEntity<ApiResponse<List<TransitOperatorDto>>> getOperators(
            @RequestParam(required = false) String category
    ) {
        var entities = (category != null && !category.isBlank())
                ? transitOperatorRepository.findByOperatorCategoryIgnoreCaseOrderByOperatorNameAsc(category.trim())
                : transitOperatorRepository.findAllByOrderByOperatorCategoryAscOperatorNameAsc();
        List<TransitOperatorDto> result = entities.stream()
                .map(o -> new TransitOperatorDto(
                        o.getId(), o.getOperatorCode(), o.getOperatorName(), o.getOperatorCategory(),
                        o.getStateName(), o.getWebsiteUrl(), o.getDataSource(), o.getLicenseNote(), o.isVerified()))
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(result));
    }

    @GetMapping("/api/public/transit/delhi-live")
    public ResponseEntity<ApiResponse<DelhiLiveStatusDto>> getDelhiLiveStatus() {
        return ResponseEntity.ok(ApiResponse.ok(gtfsImportService.checkDelhiLiveStatus()));
    }

    @GetMapping("/api/admin/transit/gtfs-feeds")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<List<IndiaGtfsFeedDto>>> listIndiaGtfsFeeds() {
        return ResponseEntity.ok(ApiResponse.ok(gtfsImportService.fetchIndiaGtfsCatalog()));
    }

    @PostMapping("/api/admin/transit/import-gtfs")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<GtfsImportResultDto>> importGtfsFeed(
            @Valid @RequestBody GtfsImportRequest request
    ) {
        int maxRoutes = request.maxRoutes() != null ? request.maxRoutes() : 10;
        int maxTrips = request.maxTripsPerRoute() != null ? request.maxTripsPerRoute() : 2;
        GtfsImportResultDto res = gtfsImportService.importFeedById(request.feedId(), maxRoutes, maxTrips);
        return ResponseEntity.ok(ApiResponse.ok("GTFS schedules imported into BusBuddy PostgreSQL", res));
    }
}
