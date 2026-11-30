package com.busbuddy.dto.transit;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public class TransitDtos {

    public record IndianCityDto(
            UUID id,
            String cityName,
            String stateName,
            String citySlug,
            Double latitude,
            Double longitude,
            boolean majorHub
    ) {}

    public record TransitOperatorDto(
            UUID id,
            String operatorCode,
            String operatorName,
            String operatorCategory,
            String stateName,
            String websiteUrl,
            String dataSource,
            String licenseNote,
            boolean verified
    ) {}

    public record IndiaGtfsFeedDto(
            String id,
            String name,
            String state,
            String downloadUrl,
            String mirrorUrl,
            String mapUrl,
            List<String> modes,
            List<String> agencies,
            int routesCount,
            int stopsCount,
            int tripsCount,
            String serviceStart,
            String serviceEnd,
            String sourceName,
            String sourceUrl,
            String licence
    ) {}

    public record GtfsImportRequest(
            @NotBlank(message = "Feed ID is required")
            String feedId,
            @Min(1) @Max(50)
            Integer maxRoutes,
            @Min(1) @Max(5)
            Integer maxTripsPerRoute
    ) {}

    public record GtfsImportResultDto(
            String feedId,
            String feedName,
            String stateName,
            int busesCreatedOrUpdated,
            int routesCreatedOrUpdated,
            int stopsImported,
            int tripsImported,
            String sourceAttribution,
            OffsetDateTime importedAt
    ) {}

    public record DelhiLiveStatusDto(
            boolean apiKeyConfigured,
            String feedName,
            String endpointUrl,
            int activeVehiclesObserved,
            String message,
            OffsetDateTime checkedAt
    ) {}
}
