package com.busbuddy.service;

import com.busbuddy.dto.trip.TripDtos.SeatDto;
import com.busbuddy.dto.trip.TripDtos.TripAvailabilityDto;
import com.busbuddy.dto.trip.TripDtos.TripDto;
import com.busbuddy.dto.trip.TripDtos.TripRequest;
import com.busbuddy.entity.Bus;
import com.busbuddy.entity.Route;
import com.busbuddy.entity.Trip;
import com.busbuddy.exception.BusinessRuleException;
import com.busbuddy.exception.ResourceNotFoundException;
import com.busbuddy.mapper.DtoMapper;
import com.busbuddy.repository.BusRepository;
import com.busbuddy.repository.RouteRepository;
import com.busbuddy.repository.SeatRepository;
import com.busbuddy.repository.TripRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class TripService {

    private final TripRepository tripRepository;
    private final BusRepository busRepository;
    private final RouteRepository routeRepository;
    private final SeatRepository seatRepository;
    private final SeatGenerationService seatGenerationService;
    private final YaanmitraTransitService yaanmitraTransitService;
    private final DtoMapper mapper;
    private final AuditLogService auditLogService;

    public TripService(
            TripRepository tripRepository,
            BusRepository busRepository,
            RouteRepository routeRepository,
            SeatRepository seatRepository,
            SeatGenerationService seatGenerationService,
            YaanmitraTransitService yaanmitraTransitService,
            DtoMapper mapper,
            AuditLogService auditLogService
    ) {
        this.tripRepository = tripRepository;
        this.busRepository = busRepository;
        this.routeRepository = routeRepository;
        this.seatRepository = seatRepository;
        this.seatGenerationService = seatGenerationService;
        this.yaanmitraTransitService = yaanmitraTransitService;
        this.mapper = mapper;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<TripDto> searchTrips(
            String source,
            String destination,
            LocalDate date,
            int passengers,
            String acType,
            String seatLayout,
            String operatorName,
            BigDecimal minFare,
            BigDecimal maxFare,
            String departureSlot,
            String sortBy
    ) {
        return searchTrips(source, destination, date, passengers, acType, seatLayout, operatorName,
                minFare, maxFare, departureSlot, sortBy, null, true);
    }

    @Transactional(readOnly = true)
    public List<TripDto> searchTrips(
            String source,
            String destination,
            LocalDate date,
            int passengers,
            String acType,
            String seatLayout,
            String operatorName,
            BigDecimal minFare,
            BigDecimal maxFare,
            String departureSlot,
            String sortBy,
            String sourceTypeFilter,
            boolean includeExternal
    ) {
        OffsetDateTime startOfDay = date != null
                ? date.atStartOfDay().atOffset(ZoneOffset.of("+05:30"))
                : OffsetDateTime.now().minusHours(1);
        OffsetDateTime endOfDay = date != null
                ? date.plusDays(1).atStartOfDay().atOffset(ZoneOffset.of("+05:30"))
                : null;
        int minPassengers = Math.max(1, passengers);

        Specification<Trip> spec = (root, query, cb) -> {
            List<Predicate> preds = new ArrayList<>();
            var busJoin = root.join("bus");
            var routeJoin = root.join("route");

            preds.add(root.get("tripStatus").in("SCHEDULED", "BOARDING"));
            preds.add(cb.equal(busJoin.get("operationalStatus"), "ACTIVE"));
            preds.add(cb.equal(routeJoin.get("status"), "ACTIVE"));
            preds.add(cb.greaterThanOrEqualTo(root.get("availableSeats"), minPassengers));
            preds.add(cb.greaterThanOrEqualTo(root.get("departureTime"), startOfDay));

            if (endOfDay != null) {
                preds.add(cb.lessThan(root.get("departureTime"), endOfDay));
            }
            if (source != null && !source.isBlank()) {
                preds.add(cb.equal(cb.lower(routeJoin.get("sourceCity")), source.trim().toLowerCase()));
            }
            if (destination != null && !destination.isBlank()) {
                preds.add(cb.equal(cb.lower(routeJoin.get("destinationCity")), destination.trim().toLowerCase()));
            }
            if (acType != null && !acType.isBlank()) {
                preds.add(cb.equal(busJoin.get("acType"), acType.trim().toUpperCase()));
            }
            if (seatLayout != null && !seatLayout.isBlank()) {
                preds.add(cb.equal(busJoin.get("seatLayoutType"), seatLayout.trim().toUpperCase()));
            }
            if (operatorName != null && !operatorName.isBlank()) {
                preds.add(cb.like(cb.lower(busJoin.get("operatorName")), "%" + operatorName.trim().toLowerCase() + "%"));
            }
            if (minFare != null) {
                preds.add(cb.greaterThanOrEqualTo(root.get("fare"), minFare));
            }
            if (maxFare != null) {
                preds.add(cb.lessThanOrEqualTo(root.get("fare"), maxFare));
            }
            if (sourceTypeFilter != null && !sourceTypeFilter.isBlank() && !"ALL".equalsIgnoreCase(sourceTypeFilter)) {
                preds.add(cb.equal(cb.upper(root.get("sourceType")), sourceTypeFilter.trim().toUpperCase()));
            }
            return cb.and(preds.toArray(new Predicate[0]));
        };

        List<TripDto> results = new ArrayList<>();
        if (!"LIVE_EXTERNAL".equalsIgnoreCase(sourceTypeFilter)) {
            List<Trip> matches = tripRepository.findAll(spec);
            if (departureSlot != null && !departureSlot.isBlank()) {
                matches = matches.stream().filter(t -> matchesSlot(t.getDepartureTime(), departureSlot)).toList();
            }
            matches.stream().map(mapper::toTripDto).forEach(results::add);
        }

        boolean shouldFetchExternal = includeExternal
                && source != null && !source.isBlank()
                && destination != null && !destination.isBlank()
                && (sourceTypeFilter == null || sourceTypeFilter.isBlank()
                    || "ALL".equalsIgnoreCase(sourceTypeFilter)
                    || "LIVE_EXTERNAL".equalsIgnoreCase(sourceTypeFilter));

        if (shouldFetchExternal) {
            List<TripDto> externalOptions = yaanmitraTransitService.searchBusOptions(source, destination, date, minPassengers);
            externalOptions.stream()
                    .filter(t -> acType == null || acType.isBlank() || acType.trim().equalsIgnoreCase(t.bus().acType()))
                    .filter(t -> seatLayout == null || seatLayout.isBlank() || seatLayout.trim().equalsIgnoreCase(t.bus().seatLayoutType()))
                    .filter(t -> operatorName == null || operatorName.isBlank()
                            || t.bus().operatorName().toLowerCase().contains(operatorName.trim().toLowerCase()))
                    .filter(t -> minFare == null || t.fare().compareTo(minFare) >= 0)
                    .filter(t -> maxFare == null || t.fare().compareTo(maxFare) <= 0)
                    .filter(t -> departureSlot == null || departureSlot.isBlank() || matchesSlot(t.departureTime(), departureSlot))
                    .forEach(results::add);
        }

        Comparator<TripDto> comparator = switch (sortBy == null ? "departure" : sortBy.toLowerCase()) {
            case "price" -> Comparator
                    .comparing((TripDto t) -> "NOT_PUBLISHED".equalsIgnoreCase(t.fareStatus()) ? 1 : 0)
                    .thenComparing(TripDto::fare)
                    .thenComparing(TripDto::departureTime);
            case "arrival" -> Comparator.comparing(TripDto::arrivalTime);
            case "duration" -> Comparator.comparingLong(TripDto::durationMinutes)
                    .thenComparing(TripDto::fare);
            default -> Comparator.comparing(TripDto::departureTime);
        };

        return results.stream().sorted(comparator).toList();
    }

    @Transactional(readOnly = true)
    public Page<TripDto> adminListTrips(String q, String status, Pageable pageable) {
        Specification<Trip> spec = (root, query, cb) -> {
            List<Predicate> preds = new ArrayList<>();
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim().toLowerCase() + "%";
                preds.add(cb.or(
                        cb.like(cb.lower(root.get("tripCode")), like),
                        cb.like(cb.lower(root.get("route").get("sourceCity")), like),
                        cb.like(cb.lower(root.get("route").get("destinationCity")), like),
                        cb.like(cb.lower(root.get("bus").get("busName")), like)
                ));
            }
            if (status != null && !status.isBlank()) {
                preds.add(cb.equal(root.get("tripStatus"), status.trim().toUpperCase()));
            }
            return cb.and(preds.toArray(new Predicate[0]));
        };
        return tripRepository.findAll(spec, pageable).map(mapper::toTripDto);
    }

    @Transactional(readOnly = true)
    public TripDto getTrip(UUID id) {
        return mapper.toTripDto(findById(id));
    }

    @Transactional(readOnly = true)
    public List<SeatDto> getTripSeats(UUID tripId) {
        findById(tripId);
        return seatRepository.findByTripIdOrderByDeckAscRowNoAscColNoAsc(tripId)
                .stream()
                .map(mapper::toSeatDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public TripAvailabilityDto getTripAvailability(UUID tripId) {
        Trip trip = findById(tripId);
        long booked = seatRepository.countByTripIdAndStatus(tripId, "BOOKED");
        return new TripAvailabilityDto(
                trip.getId(),
                trip.getTripCode(),
                trip.getTotalSeats(),
                trip.getAvailableSeats(),
                (int) booked,
                OffsetDateTime.now()
        );
    }

    @Transactional
    public TripDto createTrip(TripRequest req) {
        if (tripRepository.existsByTripCodeIgnoreCase(req.tripCode().trim())) {
            throw new BusinessRuleException("Trip code already exists: " + req.tripCode());
        }
        if (!req.arrivalTime().isAfter(req.departureTime())) {
            throw new BusinessRuleException("Arrival time must be after departure time.");
        }

        Bus bus = busRepository.findById(req.busId())
                .orElseThrow(() -> new ResourceNotFoundException("Bus not found."));
        if (!"ACTIVE".equalsIgnoreCase(bus.getOperationalStatus())) {
            throw new BusinessRuleException("Bus " + bus.getBusCode() + " is not ACTIVE.");
        }

        Route route = routeRepository.findById(req.routeId())
                .orElseThrow(() -> new ResourceNotFoundException("Route not found."));
        if (!"ACTIVE".equalsIgnoreCase(route.getStatus())) {
            throw new BusinessRuleException("Route " + route.getRouteCode() + " is not ACTIVE.");
        }

        List<Trip> overlapping = tripRepository.findOverlappingTripsForNew(
                bus.getId(), req.departureTime(), req.arrivalTime());
        if (!overlapping.isEmpty()) {
            throw new BusinessRuleException("Bus " + bus.getBusCode() + " is already assigned to overlapping trip "
                    + overlapping.get(0).getTripCode() + ".");
        }

        Trip trip = new Trip();
        trip.setTripCode(req.tripCode().trim().toUpperCase());
        trip.setBus(bus);
        trip.setRoute(route);
        trip.setDepartureTime(req.departureTime());
        trip.setArrivalTime(req.arrivalTime());
        trip.setBoardingPoints(req.boardingPoints().trim());
        trip.setDroppingPoints(req.droppingPoints().trim());
        trip.setFare(req.fare());
        trip.setTotalSeats(bus.getSeatingCapacity());
        trip.setAvailableSeats(bus.getSeatingCapacity());
        trip.setTripStatus(req.tripStatus() != null && !req.tripStatus().isBlank()
                ? req.tripStatus().trim().toUpperCase() : "SCHEDULED");
        trip.setDemo(false);
        trip.setDataSource("OPERATOR_DIRECT");
        trip.setSourceType("BOOKABLE_OPERATOR");
        trip.setFareStatus("VERIFIED_LISTED");
        trip.setSourceAttribution("Managed directly in BusBuddy Operator Fleet");

        trip = tripRepository.save(trip);
        seatGenerationService.generateSeatsForTrip(trip);

        auditLogService.log("TRIP_CREATED", "TRIP", trip.getId().toString(),
                "Scheduled trip " + trip.getTripCode() + " on bus " + bus.getBusCode());
        return mapper.toTripDto(trip);
    }

    @Transactional
    public TripDto updateTrip(UUID id, TripRequest req) {
        Trip trip = findById(id);
        if (!req.arrivalTime().isAfter(req.departureTime())) {
            throw new BusinessRuleException("Arrival time must be after departure time.");
        }

        Bus bus = busRepository.findById(req.busId())
                .orElseThrow(() -> new ResourceNotFoundException("Bus not found."));
        Route route = routeRepository.findById(req.routeId())
                .orElseThrow(() -> new ResourceNotFoundException("Route not found."));

        List<Trip> overlapping = tripRepository.findOverlappingTripsExcluding(
                bus.getId(), req.departureTime(), req.arrivalTime(), trip.getId());
        if (!overlapping.isEmpty()) {
            throw new BusinessRuleException("Bus " + bus.getBusCode() + " has an overlapping trip: "
                    + overlapping.get(0).getTripCode());
        }

        trip.setTripCode(req.tripCode().trim().toUpperCase());
        trip.setBus(bus);
        trip.setRoute(route);
        trip.setDepartureTime(req.departureTime());
        trip.setArrivalTime(req.arrivalTime());
        trip.setBoardingPoints(req.boardingPoints().trim());
        trip.setDroppingPoints(req.droppingPoints().trim());
        trip.setFare(req.fare());
        if (req.tripStatus() != null && !req.tripStatus().isBlank()) {
            trip.setTripStatus(req.tripStatus().trim().toUpperCase());
        }

        trip = tripRepository.save(trip);
        auditLogService.log("TRIP_UPDATED", "TRIP", trip.getId().toString(), "Updated trip " + trip.getTripCode());
        return mapper.toTripDto(trip);
    }

    private Trip findById(UUID id) {
        return tripRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found with id: " + id));
    }

    private boolean matchesSlot(OffsetDateTime time, String slot) {
        int hour = time.atZoneSameInstant(ZoneOffset.of("+05:30")).getHour();
        return switch (slot.toUpperCase()) {
            case "MORNING" -> hour >= 5 && hour < 12;
            case "AFTERNOON" -> hour >= 12 && hour < 17;
            case "EVENING" -> hour >= 17 && hour < 21;
            case "NIGHT" -> hour >= 21 || hour < 5;
            default -> true;
        };
    }
}
