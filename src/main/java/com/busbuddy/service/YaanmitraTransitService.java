package com.busbuddy.service;

import com.busbuddy.dto.bus.BusDtos.BusDto;
import com.busbuddy.dto.route.RouteDtos.RouteDto;
import com.busbuddy.dto.trip.TripDtos.TripDto;
import com.busbuddy.entity.ExternalSearchCache;
import com.busbuddy.entity.IndianCity;
import com.busbuddy.repository.ExternalSearchCacheRepository;
import com.busbuddy.repository.IndianCityRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class YaanmitraTransitService {

    private static final Logger log = LoggerFactory.getLogger(YaanmitraTransitService.class);
    private static final ZoneOffset IST = ZoneOffset.of("+05:30");
    private static final String PROVIDER = "YAANMITRA";
    private static final String ATTRIBUTION = "Live operator data via Yaanmitra (yaanmitra.in). Confirm on operator site before booking.";

    private final ExternalSearchCacheRepository cacheRepository;
    private final IndianCityRepository indianCityRepository;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Value("${app.transit.yaanmitra-base-url:https://yaanmitra.in/api/public/v1}")
    private String baseUrl;

    @Value("${app.transit.cache-ttl-minutes:20}")
    private int cacheTtlMinutes;

    public YaanmitraTransitService(
            ExternalSearchCacheRepository cacheRepository,
            IndianCityRepository indianCityRepository,
            ObjectMapper objectMapper
    ) {
        this.cacheRepository = cacheRepository;
        this.indianCityRepository = indianCityRepository;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    public List<TripDto> searchBusOptions(String sourceCity, String destinationCity, LocalDate travelDate, int passengers) {
        if (sourceCity == null || sourceCity.isBlank() || destinationCity == null || destinationCity.isBlank()) {
            return List.of();
        }
        String cleanSource = sourceCity.trim();
        String cleanDest = destinationCity.trim();
        if (cleanSource.equalsIgnoreCase(cleanDest)) {
            return List.of();
        }

        LocalDate effectiveDate = travelDate != null ? travelDate : LocalDate.now(IST);
        String dateKey = effectiveDate.toString();
        int pax = Math.max(1, passengers);

        try {
            String rawJson = fetchOrReadCache(cleanSource, cleanDest, dateKey, pax);
            if (rawJson == null || rawJson.isBlank()) {
                return List.of();
            }
            return parseYaanmitraBusResponse(rawJson, cleanSource, cleanDest);
        } catch (Exception ex) {
            log.warn("Yaanmitra lookup skipped for {} -> {} on {}: {}", cleanSource, cleanDest, dateKey, ex.getMessage());
            return List.of();
        }
    }

    protected String fetchOrReadCache(String sourceCity, String destinationCity, String dateKey, int passengers) throws Exception {
        Optional<ExternalSearchCache> cached = cacheRepository.findCacheEntry(sourceCity, destinationCity, dateKey, PROVIDER);
        OffsetDateTime now = OffsetDateTime.now();
        if (cached.isPresent() && cached.get().getExpiresAt().isAfter(now)) {
            return cached.get().getPayloadJson();
        }

        String fromSlug = resolveSlug(sourceCity);
        String toSlug = resolveSlug(destinationCity);
        String url = String.format("%s/routes/%s/%s?date=%s&passengers=%d",
                trimTrailingSlash(baseUrl),
                URLEncoder.encode(fromSlug, StandardCharsets.UTF_8),
                URLEncoder.encode(toSlug, StandardCharsets.UTF_8),
                URLEncoder.encode(dateKey, StandardCharsets.UTF_8),
                passengers);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(8))
                .header("Accept", "application/json")
                .header("User-Agent", "BusBuddy-SEPM-Platform/1.0")
                .GET()
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200 || response.body() == null || response.body().isBlank()) {
            log.debug("Yaanmitra API returned HTTP {} for {}", response.statusCode(), url);
            return cached.map(ExternalSearchCache::getPayloadJson).orElse(null);
        }

        ExternalSearchCache entry = cached.orElseGet(ExternalSearchCache::new);
        entry.setSourceCity(sourceCity);
        entry.setDestinationCity(destinationCity);
        entry.setTravelDate(dateKey);
        entry.setProvider(PROVIDER);
        entry.setPayloadJson(response.body());
        entry.setReadAt(now);
        entry.setExpiresAt(now.plusMinutes(Math.max(5, cacheTtlMinutes)));
        cacheRepository.save(entry);

        return response.body();
    }

    public List<TripDto> parseYaanmitraBusResponse(String json, String fallbackSource, String fallbackDest) throws Exception {
        JsonNode root = objectMapper.readTree(json);
        String fromName = root.path("from").path("name").asText(fallbackSource);
        String fromState = root.path("from").path("state").asText(null);
        String toName = root.path("to").path("name").asText(fallbackDest);
        String toState = root.path("to").path("state").asText(null);
        int roadKm = root.path("roadKm").asInt(150);

        Optional<IndianCity> srcCityOpt = indianCityRepository.findFirstByCityNameIgnoreCase(fromName);
        Optional<IndianCity> dstCityOpt = indianCityRepository.findFirstByCityNameIgnoreCase(toName);
        double srcLat = srcCityOpt.map(IndianCity::getLatitude).orElse(20.5937);
        double srcLng = srcCityOpt.map(IndianCity::getLongitude).orElse(78.9629);
        double dstLat = dstCityOpt.map(IndianCity::getLatitude).orElse(20.5937);
        double dstLng = dstCityOpt.map(IndianCity::getLongitude).orElse(78.9629);

        List<TripDto> result = new ArrayList<>();
        JsonNode modes = root.path("modes");
        if (!modes.isArray()) {
            return result;
        }

        int index = 1;
        for (JsonNode modeNode : modes) {
            if (!"bus".equalsIgnoreCase(modeNode.path("mode").asText())) {
                continue;
            }
            JsonNode options = modeNode.path("options");
            if (!options.isArray()) {
                continue;
            }
            for (JsonNode opt : options) {
                TripDto mapped = mapBusOption(opt, index++, fromName, toName, fromState, toState, roadKm, srcLat, srcLng, dstLat, dstLng);
                if (mapped != null) {
                    result.add(mapped);
                }
            }
        }
        return result;
    }

    private TripDto mapBusOption(
            JsonNode opt,
            int index,
            String fromName,
            String toName,
            String fromState,
            String toState,
            int roadKm,
            double srcLat,
            double srcLng,
            double dstLat,
            double dstLng
    ) {
        String title = nonBlankOrDefault(opt.path("title").asText(null),
                nonBlankOrDefault(opt.path("operator").asText(null), "Indian Intercity Bus"));
        String subtitle = nonBlankOrDefault(opt.path("subtitle").asText(null), "Intercity Coach");
        long durationMin = Math.max(30L, opt.path("durationMin").asLong(180L));

        OffsetDateTime depart = parseIstDateTime(opt.path("depart").asText(null));
        OffsetDateTime arrive = parseIstDateTime(opt.path("arrive").asText(null));
        if (depart == null) {
            depart = OffsetDateTime.now(IST).plusHours(2);
        }
        if (arrive == null || !arrive.isAfter(depart)) {
            arrive = depart.plusMinutes(durationMin);
        }

        BigDecimal fare = null;
        if (opt.hasNonNull("price") && opt.path("price").isNumber()) {
            fare = BigDecimal.valueOf(opt.path("price").asDouble());
        }

        String rawFareStatus = opt.path("fare").asText("");
        String fareStatus = switch (rawFareStatus.toLowerCase()) {
            case "listed" -> fare != null ? "VERIFIED_LISTED" : "NOT_PUBLISHED";
            case "estimated" -> "ESTIMATED";
            default -> fare != null ? "VERIFIED_LISTED" : "NOT_PUBLISHED";
        };
        if (fare == null) {
            fare = BigDecimal.ZERO;
        }

        String priceNote = opt.path("priceNote").isNull() ? null : opt.path("priceNote").asText(null);
        String sourceName = opt.path("source").path("name").asText("Yaanmitra");
        String bookingUrl = opt.path("source").path("url").asText(null);
        if ((bookingUrl == null || bookingUrl.isBlank()) && opt.path("bookingLinks").isArray() && !opt.path("bookingLinks").isEmpty()) {
            bookingUrl = opt.path("bookingLinks").get(0).path("url").asText(null);
        }

        String acType = inferAcType(subtitle);
        String seatLayout = inferSeatLayout(subtitle);
        String stateCombined = (fromState != null && toState != null && !fromState.equalsIgnoreCase(toState))
                ? fromState + " - " + toState
                : (fromState != null ? fromState : "India");
        String attribution = ATTRIBUTION + " (Source: " + sourceName + ")";

        String slugSeed = ("YM-" + fromName + "-" + toName + "-" + index + "-" + title).toUpperCase();
        UUID deterministicId = UUID.nameUUIDFromBytes((slugSeed + "-" + depart).getBytes(StandardCharsets.UTF_8));

        BusDto busDto = new BusDto(
                deterministicId,
                "YM-" + index,
                "EXTERNAL-LISTING",
                title,
                title + " (" + subtitle + ")",
                subtitle,
                acType,
                seatLayout,
                40,
                List.of(acType.equals("AC") ? "AC" : "Non-AC", "Verified via " + sourceName),
                "ACTIVE",
                false,
                OffsetDateTime.now(IST),
                PROVIDER,
                isLikelyGovernmentOperator(title) ? "GOVT_RTC" : "PRIVATE",
                stateCombined,
                attribution
        );

        RouteDto routeDto = new RouteDto(
                deterministicId,
                "YM-" + abbreviate(fromName) + "-" + abbreviate(toName),
                fromName,
                toName,
                srcLat,
                srcLng,
                dstLat,
                dstLng,
                Math.max(10, roadKm),
                (int) durationMin,
                "ACTIVE",
                false,
                List.of(),
                PROVIDER,
                stateCombined,
                attribution
        );

        return new TripDto(
                deterministicId,
                "YM-" + abbreviate(fromName) + abbreviate(toName) + "-" + index,
                busDto,
                routeDto,
                depart,
                arrive,
                durationMin,
                List.of(fromName + " Main Boarding Point"),
                List.of(toName + " Main Dropping Point"),
                fare,
                40,
                40,
                "SCHEDULED",
                false,
                PROVIDER,
                "LIVE_EXTERNAL",
                fareStatus,
                bookingUrl,
                attribution,
                priceNote,
                true
        );
    }

    private String resolveSlug(String cityName) {
        return indianCityRepository.findFirstByCityNameIgnoreCase(cityName)
                .map(IndianCity::getCitySlug)
                .orElseGet(() -> cityName.trim().toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", ""));
    }

    private OffsetDateTime parseIstDateTime(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return OffsetDateTime.parse(raw);
        } catch (Exception ignored) {
            try {
                return LocalDateTime.parse(raw).atOffset(IST);
            } catch (Exception ex) {
                return null;
            }
        }
    }

    private String inferAcType(String subtitle) {
        String lower = subtitle.toLowerCase();
        if (lower.contains("non-ac") || lower.contains("non ac") || lower.contains("ordinary")) {
            return "NON_AC";
        }
        return "AC";
    }

    private String inferSeatLayout(String subtitle) {
        String lower = subtitle.toLowerCase();
        boolean hasSleeper = lower.contains("sleeper");
        boolean hasSeater = lower.contains("seater") || lower.contains("semi");
        if (hasSleeper && hasSeater) return "SEATER_SLEEPER";
        if (hasSleeper) return "SLEEPER";
        return "SEATER";
    }

    private boolean isLikelyGovernmentOperator(String name) {
        String u = name.toUpperCase();
        return u.contains("RTC") || u.contains("ST ") || u.contains("MSRTC") || u.contains("KSRTC")
                || u.contains("TNSTC") || u.contains("GSRTC") || u.contains("UPSRTC") || u.contains("RSRTC")
                || u.contains("HRTC") || u.contains("WBTC") || u.contains("KTCL");
    }

    private String abbreviate(String city) {
        String cleaned = city.replaceAll("[^A-Za-z]", "").toUpperCase();
        return cleaned.length() >= 3 ? cleaned.substring(0, 3) : cleaned;
    }

    private String trimTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private String nonBlankOrDefault(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value.trim();
    }
}
