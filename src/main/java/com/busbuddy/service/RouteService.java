package com.busbuddy.service;

import com.busbuddy.dto.route.RouteDtos.RouteDto;
import com.busbuddy.dto.route.RouteDtos.RouteRequest;
import com.busbuddy.dto.route.RouteDtos.RouteStopRequest;
import com.busbuddy.entity.Route;
import com.busbuddy.entity.RouteStop;
import com.busbuddy.exception.BusinessRuleException;
import com.busbuddy.exception.ResourceNotFoundException;
import com.busbuddy.mapper.DtoMapper;
import com.busbuddy.repository.IndianCityRepository;
import com.busbuddy.repository.RouteRepository;
import com.busbuddy.repository.TripRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class RouteService {

    private final RouteRepository routeRepository;
    private final TripRepository tripRepository;
    private final IndianCityRepository indianCityRepository;
    private final DtoMapper mapper;
    private final AuditLogService auditLogService;

    public RouteService(
            RouteRepository routeRepository,
            TripRepository tripRepository,
            IndianCityRepository indianCityRepository,
            DtoMapper mapper,
            AuditLogService auditLogService
    ) {
        this.routeRepository = routeRepository;
        this.tripRepository = tripRepository;
        this.indianCityRepository = indianCityRepository;
        this.mapper = mapper;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public Page<RouteDto> listRoutes(String q, Pageable pageable) {
        return routeRepository.search(q == null ? "" : q.trim(), pageable).map(mapper::toRouteDto);
    }

    @Transactional(readOnly = true)
    public RouteDto getRoute(UUID id) {
        return mapper.toRouteDto(findById(id));
    }

    public List<String> getAvailableCities() {
        List<String> sources = routeRepository.findDistinctSourceCities();
        List<String> destinations = routeRepository.findDistinctDestinationCities();
        List<String> allIndia = indianCityRepository.findAllCityNames();
        return java.util.stream.Stream.of(sources, destinations, allIndia)
                .flatMap(List::stream)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .sorted(String::compareToIgnoreCase)
                .toList();
    }

    @Transactional
    public RouteDto createRoute(RouteRequest req) {
        if (req.sourceCity().trim().equalsIgnoreCase(req.destinationCity().trim())) {
            throw new BusinessRuleException("Source city and destination city cannot be the same.");
        }
        if (routeRepository.existsByRouteCodeIgnoreCase(req.routeCode().trim())) {
            throw new BusinessRuleException("Route code already exists: " + req.routeCode());
        }

        Route route = new Route();
        applyRequest(route, req);
        route.setDemo(false);
        route = routeRepository.save(route);

        auditLogService.log("ROUTE_CREATED", "ROUTE", route.getId().toString(),
                "Created route " + route.getRouteCode() + ": " + route.getSourceCity() + " -> " + route.getDestinationCity());
        return mapper.toRouteDto(route);
    }

    @Transactional
    public RouteDto updateRoute(UUID id, RouteRequest req) {
        Route route = findById(id);
        if (req.sourceCity().trim().equalsIgnoreCase(req.destinationCity().trim())) {
            throw new BusinessRuleException("Source city and destination city cannot be the same.");
        }
        if (!route.getRouteCode().equalsIgnoreCase(req.routeCode().trim())
                && routeRepository.existsByRouteCodeIgnoreCase(req.routeCode().trim())) {
            throw new BusinessRuleException("Route code already exists: " + req.routeCode());
        }

        applyRequest(route, req);
        route = routeRepository.save(route);
        auditLogService.log("ROUTE_UPDATED", "ROUTE", route.getId().toString(), "Updated route " + route.getRouteCode());
        return mapper.toRouteDto(route);
    }

    @Transactional
    public void deleteRoute(UUID id) {
        Route route = findById(id);
        if (tripRepository.existsByRouteId(id)) {
            throw new BusinessRuleException("Cannot delete route with scheduled trips. Set status to INACTIVE instead.");
        }
        routeRepository.delete(route);
        auditLogService.log("ROUTE_DELETED", "ROUTE", id.toString(), "Deleted route " + route.getRouteCode());
    }

    private Route findById(UUID id) {
        return routeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Route not found with id: " + id));
    }

    private void applyRequest(Route route, RouteRequest req) {
        route.setRouteCode(req.routeCode().trim().toUpperCase());
        route.setSourceCity(req.sourceCity().trim());
        route.setDestinationCity(req.destinationCity().trim());
        route.setSourceLat(req.sourceLat());
        route.setSourceLng(req.sourceLng());
        route.setDestLat(req.destLat());
        route.setDestLng(req.destLng());
        route.setDistanceKm(req.distanceKm());
        route.setEstimatedDurationMinutes(req.estimatedDurationMinutes());
        if (req.status() != null && !req.status().isBlank()) {
            route.setStatus(req.status().trim().toUpperCase());
        }

        route.getStops().clear();
        if (req.stops() != null) {
            for (RouteStopRequest s : req.stops()) {
                RouteStop stop = new RouteStop();
                stop.setRoute(route);
                stop.setStopOrder(s.stopOrder());
                stop.setStopName(s.stopName().trim());
                stop.setCityName(s.cityName().trim());
                stop.setLatitude(s.latitude());
                stop.setLongitude(s.longitude());
                stop.setArrivalOffsetMinutes(s.arrivalOffsetMinutes());
                stop.setBoardingPoint(s.boardingPoint());
                stop.setDroppingPoint(s.droppingPoint());
                route.getStops().add(stop);
            }
        }
    }
}
