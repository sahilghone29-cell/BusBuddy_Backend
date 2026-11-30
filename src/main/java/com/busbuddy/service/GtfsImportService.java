package com.busbuddy.service;

import com.busbuddy.dto.transit.TransitDtos.DelhiLiveStatusDto;
import com.busbuddy.dto.transit.TransitDtos.GtfsImportResultDto;
import com.busbuddy.dto.transit.TransitDtos.IndiaGtfsFeedDto;
import com.busbuddy.entity.Bus;
import com.busbuddy.entity.Route;
import com.busbuddy.entity.RouteStop;
import com.busbuddy.entity.Trip;
import com.busbuddy.exception.BusinessRuleException;
import com.busbuddy.exception.ResourceNotFoundException;
import com.busbuddy.repository.BusRepository;
import com.busbuddy.repository.RouteRepository;
import com.busbuddy.repository.TripRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Service
public class GtfsImportService {

    private static final Logger log = LoggerFactory.getLogger(GtfsImportService.class);
    private static final ZoneOffset IST = ZoneOffset.of("+05:30");

    private final BusRepository busRepository;
    private final RouteRepository routeRepository;
    private final TripRepository tripRepository;
    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Value("${app.transit.india-gtfs-feeds-url:https://raw.githubusercontent.com/reclaimchennai/India_GTFS/main/feeds.json}")
    private String feedsUrl;

    @Value("${app.transit.delhi-otd-api-key:}")
    private String delhiOtdApiKey;

    @Value("${app.transit.delhi-otd-realtime-url:https://otd.delhi.gov.in/api/realtime/VehiclePositions.pb}")
    private String delhiOtdRealtimeUrl;

    public GtfsImportService(
            BusRepository busRepository,
            RouteRepository routeRepository,
            TripRepository tripRepository,
            AuditLogService auditLogService,
            ObjectMapper objectMapper
    ) {
        this.busRepository = busRepository;
        this.routeRepository = routeRepository;
        this.tripRepository = tripRepository;
        this.auditLogService = auditLogService;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    public List<IndiaGtfsFeedDto> fetchIndiaGtfsCatalog() {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(feedsUrl))
                    .timeout(Duration.ofSeconds(15))
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new BusinessRuleException("Unable to load India_GTFS catalog (HTTP " + response.statusCode() + ").");
            }
            return parseFeedsCatalogJson(response.body());
        } catch (BusinessRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessRuleException("Failed to fetch India_GTFS catalog: " + ex.getMessage());
        }
    }

    public List<IndiaGtfsFeedDto> parseFeedsCatalogJson(String json) throws Exception {
        JsonNode root = objectMapper.readTree(json);
        JsonNode feeds = root.path("feeds");
        List<IndiaGtfsFeedDto> list = new ArrayList<>();
        if (!feeds.isArray()) {
            return list;
        }
        for (JsonNode f : feeds) {
            List<String> modes = readStringArray(f.path("modes"));
            if (!modes.isEmpty() && modes.stream().noneMatch("bus"::equalsIgnoreCase)) {
                continue;
            }
            list.add(new IndiaGtfsFeedDto(
                    f.path("id").asText(),
                    f.path("name").asText(),
                    f.path("state").asText(null),
                    f.path("download").asText(null),
                    f.path("mirror").asText(null),
                    f.path("map").asText(null),
                    modes,
                    readStringArray(f.path("agencies")),
                    f.path("routes").asInt(0),
                    f.path("stops").asInt(0),
                    f.path("trips").asInt(0),
                    f.path("service_start").asText(null),
                    f.path("service_end").asText(null),
                    f.path("source").path("name").asText(null),
                    f.path("source").path("url").asText(null),
                    f.path("source").path("licence").isNull() ? null : f.path("source").path("licence").asText(null)
            ));
        }
        return list;
    }

    @Transactional
    public GtfsImportResultDto importFeedById(String feedId, int maxRoutes, int maxTripsPerRoute) {
        IndiaGtfsFeedDto feed = fetchIndiaGtfsCatalog().stream()
                .filter(f -> f.id().equalsIgnoreCase(feedId.trim()))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("India_GTFS feed not found: " + feedId));

        String downloadUrl = feed.downloadUrl() != null && !feed.downloadUrl().isBlank()
                ? feed.downloadUrl()
                : feed.mirrorUrl();
        if (downloadUrl == null || downloadUrl.isBlank()) {
            throw new BusinessRuleException("No GTFS archive download URL available for feed: " + feedId);
        }

        byte[] zipBytes = downloadZipWithFallback(downloadUrl, feed.mirrorUrl());
        String sourceAttribution = "India_GTFS (" + feed.id() + ") via "
                + (feed.sourceUrl() != null ? feed.sourceUrl() : "github.com/reclaimchennai/India_GTFS");

        GtfsImportResultDto result = importGtfsZipStream(
                feed.id(),
                feed.name(),
                feed.state(),
                sourceAttribution,
                new ByteArrayInputStream(zipBytes),
                Math.clamp(maxRoutes, 1, 50),
                Math.clamp(maxTripsPerRoute, 1, 5)
        );

        auditLogService.log("GTFS_FEED_IMPORTED", "TRANSIT_FEED", feed.id(),
                String.format("Imported %s (%s): %d routes, %d trips, %d stops",
                        feed.name(), feed.state(), result.routesCreatedOrUpdated(),
                        result.tripsImported(), result.stopsImported()));
        return result;
    }

    @Transactional
    public GtfsImportResultDto importGtfsZipStream(
            String feedId,
            String feedName,
            String stateName,
            String sourceAttribution,
            InputStream zipInputStream,
            int maxRoutes,
            int maxTripsPerRoute
    ) {
        Map<String, Map<String, String>> agencies = new LinkedHashMap<>();
        Map<String, GtfsStop> stops = new LinkedHashMap<>();
        Map<String, GtfsRoute> routes = new LinkedHashMap<>();
        Map<String, GtfsTrip> tripsByRoute = new LinkedHashMap<>();
        Map<String, List<GtfsStopTime>> stopTimesByTrip = new HashMap<>();

        try (ZipInputStream zis = new ZipInputStream(zipInputStream, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String name = entry.getName().toLowerCase();
                if (name.endsWith("agency.txt")) {
                    for (Map<String, String> row : parseCsv(zis, 10)) {
                        agencies.put(row.getOrDefault("agency_id", "DEFAULT"), row);
                    }
                } else if (name.endsWith("stops.txt")) {
                    for (Map<String, String> row : parseCsv(zis, 15000)) {
                        String id = row.get("stop_id");
                        String stopName = row.get("stop_name");
                        Double lat = parseDoubleOrNull(row.get("stop_lat"));
                        Double lon = parseDoubleOrNull(row.get("stop_lon"));
                        if (id != null && stopName != null && lat != null && lon != null) {
                            stops.put(id, new GtfsStop(id, stopName, lat, lon));
                        }
                    }
                } else if (name.endsWith("routes.txt")) {
                    int count = 0;
                    for (Map<String, String> row : parseCsv(zis, maxRoutes * 8)) {
                        String id = row.get("route_id");
                        if (id != null) {
                            routes.put(id, new GtfsRoute(
                                    id,
                                    row.getOrDefault("agency_id", "DEFAULT"),
                                    row.getOrDefault("route_short_name", ""),
                                    row.getOrDefault("route_long_name", "")
                            ));
                            if (++count >= maxRoutes * 8) break;
                        }
                    }
                } else if (name.endsWith("trips.txt")) {
                    for (Map<String, String> row : parseCsv(zis, 25000)) {
                        String routeId = row.get("route_id");
                        String tripId = row.get("trip_id");
                        if (routeId != null && tripId != null && routes.containsKey(routeId) && !tripsByRoute.containsKey(routeId)) {
                            tripsByRoute.put(routeId, new GtfsTrip(tripId, routeId, row.getOrDefault("trip_headsign", "")));
                        }
                    }
                } else if (name.endsWith("stop_times.txt")) {
                    Set<String> selectedTripIds = new HashSet<>();
                    tripsByRoute.values().forEach(t -> selectedTripIds.add(t.tripId()));
                    // Stream without loading millions of rows into memory if trips.txt already arrived
                    for (Map<String, String> row : parseCsv(zis, 80000)) {
                        String tripId = row.get("trip_id");
                        if (tripId == null) continue;
                        if (!selectedTripIds.isEmpty() && !selectedTripIds.contains(tripId)) continue;
                        int seq = parseIntOrDefault(row.get("stop_sequence"), 1);
                        String stopId = row.get("stop_id");
                        String dep = row.getOrDefault("departure_time", "08:00:00");
                        if (stopId != null) {
                            stopTimesByTrip.computeIfAbsent(tripId, k -> new ArrayList<>())
                                    .add(new GtfsStopTime(tripId, stopId, dep, seq));
                        }
                    }
                }
            }
        } catch (Exception ex) {
            throw new BusinessRuleException("Failed to read GTFS archive for " + feedId + ": " + ex.getMessage());
        }

        String agencyName = agencies.values().stream()
                .map(a -> a.getOrDefault("agency_name", feedName))
                .filter(s -> s != null && !s.isBlank())
                .findFirst()
                .orElse(feedName);
        String cleanFeedCode = sanitizeCode(feedId, 10);

        Bus bus = upsertGtfsBus(cleanFeedCode, agencyName, feedName, stateName, sourceAttribution);
        int routeCount = 0;
        int stopCount = 0;
        int tripCount = 0;

        for (GtfsRoute gtfsRoute : routes.values()) {
            if (routeCount >= maxRoutes) break;
            GtfsTrip sampleTrip = tripsByRoute.get(gtfsRoute.routeId());
            if (sampleTrip == null) continue;
            List<GtfsStopTime> times = stopTimesByTrip.get(sampleTrip.tripId());
            if (times == null || times.size() < 2) continue;

            times.sort(Comparator.comparingInt(GtfsStopTime::sequence));
            GtfsStopTime firstSt = times.get(0);
            GtfsStopTime lastSt = times.get(times.size() - 1);
            GtfsStop firstStop = stops.get(firstSt.stopId());
            GtfsStop lastStop = stops.get(lastSt.stopId());
            if (firstStop == null || lastStop == null) continue;

            String srcCity = truncate(firstStop.stopName(), 75);
            String dstCity = truncate(lastStop.stopName(), 75);
            if (srcCity.equalsIgnoreCase(dstCity)) {
                dstCity = truncate(dstCity + " Terminus", 75);
            }

            int durationMin = Math.max(25, Math.abs(parseGtfsMinutes(lastSt.departureTime()) - parseGtfsMinutes(firstSt.departureTime())));
            int distanceKm = Math.max(5, (int) Math.round(haversineKm(firstStop.lat(), firstStop.lon(), lastStop.lat(), lastStop.lon())));

            String routeCode = sanitizeCode("G-" + cleanFeedCode + "-" + gtfsRoute.routeId(), 30);
            Route route = routeRepository.findByRouteCodeIgnoreCase(routeCode).orElseGet(Route::new);
            route.setRouteCode(routeCode);
            route.setSourceCity(srcCity);
            route.setDestinationCity(dstCity);
            route.setSourceLat(firstStop.lat());
            route.setSourceLng(firstStop.lon());
            route.setDestLat(lastStop.lat());
            route.setDestLng(lastStop.lon());
            route.setDistanceKm(distanceKm);
            route.setEstimatedDurationMinutes(durationMin);
            route.setStatus("ACTIVE");
            route.setDemo(false);
            route.setDataSource("INDIA_GTFS");
            route.setStateName(stateName);
            route.setSourceAttribution(truncate(sourceAttribution, 255));

            route.getStops().clear();
            int maxStopsToKeep = Math.min(times.size(), 8);
            int startMinutes = parseGtfsMinutes(firstSt.departureTime());
            for (int i = 0; i < maxStopsToKeep; i++) {
                int idx = (i == maxStopsToKeep - 1) ? times.size() - 1 : (int) Math.floor((double) i * (times.size() - 1) / Math.max(1, maxStopsToKeep - 1));
                GtfsStopTime st = times.get(idx);
                GtfsStop gs = stops.get(st.stopId());
                if (gs == null) continue;
                RouteStop rs = new RouteStop();
                rs.setRoute(route);
                rs.setStopOrder(i + 1);
                rs.setStopName(truncate(gs.stopName(), 115));
                rs.setCityName(truncate(stateName != null ? stateName : gs.stopName(), 75));
                rs.setLatitude(gs.lat());
                rs.setLongitude(gs.lon());
                rs.setArrivalOffsetMinutes(Math.max(0, parseGtfsMinutes(st.departureTime()) - startMinutes));
                rs.setBoardingPoint(i == 0 || i < maxStopsToKeep - 1);
                rs.setDroppingPoint(i > 0);
                route.getStops().add(rs);
                stopCount++;
            }

            route = routeRepository.save(route);
            routeCount++;

            LocalTime baseTime = parseLocalTimeSafe(firstSt.departureTime());
            for (int dayOffset = 1; dayOffset <= maxTripsPerRoute; dayOffset++) {
                String tripCode = sanitizeCode("GT-" + cleanFeedCode + "-" + routeCount + "-D" + dayOffset, 35);
                if (tripRepository.existsByTripCodeIgnoreCase(tripCode)) continue;
                OffsetDateTime dep = LocalDate.now(IST).plusDays(dayOffset).atTime(baseTime).atOffset(IST);
                OffsetDateTime arr = dep.plusMinutes(durationMin);

                Trip trip = new Trip();
                trip.setTripCode(tripCode);
                trip.setBus(bus);
                trip.setRoute(route);
                trip.setDepartureTime(dep);
                trip.setArrivalTime(arr);
                trip.setBoardingPoints(firstStop.stopName());
                trip.setDroppingPoints(lastStop.stopName());
                trip.setFare(BigDecimal.ZERO);
                trip.setTotalSeats(bus.getSeatingCapacity());
                trip.setAvailableSeats(bus.getSeatingCapacity());
                trip.setTripStatus("SCHEDULED");
                trip.setDemo(false);
                trip.setDataSource("INDIA_GTFS");
                trip.setSourceType("STATIC_SCHEDULE");
                trip.setFareStatus("NOT_PUBLISHED");
                trip.setSourceAttribution(truncate(sourceAttribution, 255));
                trip.setLastSyncedAt(OffsetDateTime.now(IST));
                tripRepository.save(trip);
                tripCount++;
            }
        }

        return new GtfsImportResultDto(
                feedId,
                feedName,
                stateName,
                1,
                routeCount,
                stopCount,
                tripCount,
                sourceAttribution,
                OffsetDateTime.now(IST)
        );
    }

    public DelhiLiveStatusDto checkDelhiLiveStatus() {
        OffsetDateTime now = OffsetDateTime.now(IST);
        if (delhiOtdApiKey == null || delhiOtdApiKey.isBlank()) {
            return new DelhiLiveStatusDto(
                    false,
                    "Delhi Open Transit Data (GTFS-RT VehiclePositions)",
                    delhiOtdRealtimeUrl,
                    0,
                    "Static Delhi GTFS schedules are supported via India_GTFS. Set DELHI_OTD_API_KEY from otd.delhi.gov.in to poll live GPS telemetry.",
                    now
            );
        }
        try {
            String url = delhiOtdRealtimeUrl + "?key=" + delhiOtdApiKey.trim();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    .GET()
                    .build();
            HttpResponse<byte[]> resp = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            boolean ok = resp.statusCode() == 200 && resp.body() != null && resp.body().length > 0;
            return new DelhiLiveStatusDto(
                    true,
                    "Delhi Open Transit Data (GTFS-RT VehiclePositions)",
                    delhiOtdRealtimeUrl,
                    ok ? Math.max(1, resp.body().length / 120) : 0,
                    ok ? "Delhi OTD protobuf feed reachable (" + resp.body().length + " bytes)."
                       : "Delhi OTD returned HTTP " + resp.statusCode(),
                    now
            );
        } catch (Exception ex) {
            return new DelhiLiveStatusDto(
                    true,
                    "Delhi Open Transit Data (GTFS-RT VehiclePositions)",
                    delhiOtdRealtimeUrl,
                    0,
                    "Unable to reach Delhi OTD feed: " + ex.getMessage(),
                    now
            );
        }
    }

    private Bus upsertGtfsBus(String cleanFeedCode, String agencyName, String feedName, String stateName, String attribution) {
        String busCode = sanitizeCode("GTFS-" + cleanFeedCode, 30);
        return busRepository.findFirstByBusCodeIgnoreCase(busCode)
                .orElseGet(() -> {
                    Bus b = new Bus();
                    b.setBusCode(busCode);
                    b.setRegistrationNumber(sanitizeCode("GTFS-REG-" + cleanFeedCode, 30));
                    b.setOperatorName(truncate(agencyName, 118));
                    b.setBusName(truncate(feedName + " GTFS Fleet", 118));
                    b.setBusType("GTFS Scheduled Bus");
                    b.setAcType("NON_AC");
                    b.setSeatLayoutType("SEATER");
                    b.setSeatingCapacity(42);
                    b.setAmenities("Official GTFS Schedule,Stop Coordinates");
                    b.setOperationalStatus("ACTIVE");
                    b.setDemo(false);
                    b.setDataSource("INDIA_GTFS");
                    b.setOperatorCategory("GOVT_RTC");
                    b.setStateName(truncate(stateName, 98));
                    b.setSourceAttribution(truncate(attribution, 255));
                    return busRepository.save(b);
                });
    }

    private byte[] downloadZipWithFallback(String primary, String mirror) {
        try {
            return downloadBytes(primary);
        } catch (Exception firstEx) {
            if (mirror != null && !mirror.isBlank() && !mirror.equals(primary)) {
                try {
                    return downloadBytes(mirror);
                } catch (Exception secondEx) {
                    throw new BusinessRuleException("Failed downloading GTFS zip from primary and mirror: " + secondEx.getMessage());
                }
            }
            throw new BusinessRuleException("Failed downloading GTFS zip: " + firstEx.getMessage());
        }
    }

    private byte[] downloadBytes(String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(25))
                .GET()
                .build();
        HttpResponse<byte[]> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofByteArray());
        if (resp.statusCode() != 200 || resp.body() == null || resp.body().length == 0) {
            throw new BusinessRuleException("HTTP " + resp.statusCode() + " from " + url);
        }
        return resp.body();
    }

    private List<Map<String, String>> parseCsv(InputStream is, int maxRows) throws Exception {
        BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
        String headerLine = reader.readLine();
        if (headerLine == null) return List.of();
        headerLine = headerLine.replace("\uFEFF", "");
        List<String> headers = splitCsvLine(headerLine);
        List<Map<String, String>> rows = new ArrayList<>();
        String line;
        while ((line = reader.readLine()) != null && rows.size() < maxRows) {
            if (line.isBlank()) continue;
            List<String> values = splitCsvLine(line);
            Map<String, String> map = new HashMap<>();
            for (int i = 0; i < headers.size() && i < values.size(); i++) {
                map.put(headers.get(i).trim(), values.get(i).trim());
            }
            rows.add(map);
        }
        return rows;
    }

    private List<String> splitCsvLine(String line) {
        List<String> tokens = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == ',' && !inQuotes) {
                tokens.add(sb.toString());
                sb.setLength(0);
            } else {
                sb.append(c);
            }
        }
        tokens.add(sb.toString());
        return tokens;
    }

    private List<String> readStringArray(JsonNode node) {
        List<String> list = new ArrayList<>();
        if (node.isArray()) {
            node.forEach(item -> list.add(item.asText()));
        }
        return list;
    }

    private Double parseDoubleOrNull(String v) {
        try { return v == null || v.isBlank() ? null : Double.parseDouble(v.trim()); }
        catch (NumberFormatException ex) { return null; }
    }

    private int parseIntOrDefault(String v, int fallback) {
        try { return v == null || v.isBlank() ? fallback : Integer.parseInt(v.trim()); }
        catch (NumberFormatException ex) { return fallback; }
    }

    private int parseGtfsMinutes(String hhmmss) {
        try {
            String[] p = hhmmss.trim().split(":");
            return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]);
        } catch (Exception ex) {
            return 480;
        }
    }

    private LocalTime parseLocalTimeSafe(String hhmmss) {
        try {
            String[] p = hhmmss.trim().split(":");
            int h = Integer.parseInt(p[0]) % 24;
            int m = Integer.parseInt(p[1]) % 60;
            return LocalTime.of(h, m);
        } catch (Exception ex) {
            return LocalTime.of(8, 0);
        }
    }

    private double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * r * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private String sanitizeCode(String raw, int maxLen) {
        String clean = raw.toUpperCase().replaceAll("[^A-Z0-9-]", "-").replaceAll("-+", "-");
        return truncate(clean, maxLen);
    }

    private String truncate(String val, int maxLen) {
        if (val == null) return null;
        String t = val.trim();
        return t.length() <= maxLen ? t : t.substring(0, maxLen);
    }

    private record GtfsStop(String stopId, String stopName, double lat, double lon) {}
    private record GtfsRoute(String routeId, String agencyId, String shortName, String longName) {}
    private record GtfsTrip(String tripId, String routeId, String headsign) {}
    private record GtfsStopTime(String tripId, String stopId, String departureTime, int sequence) {}
}
