package com.busbuddy.service;

import com.busbuddy.dto.dashboard.DashboardDtos.*;
import com.busbuddy.entity.Booking;
import com.busbuddy.entity.Bus;
import com.busbuddy.entity.Trip;
import com.busbuddy.mapper.DtoMapper;
import com.busbuddy.repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class DashboardReportService {

    private static final ZoneOffset IST = ZoneOffset.of("+05:30");

    private final BusRepository busRepository;
    private final RouteRepository routeRepository;
    private final TripRepository tripRepository;
    private final CustomerRepository customerRepository;
    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final AuditLogRepository auditLogRepository;
    private final DtoMapper mapper;

    public DashboardReportService(
            BusRepository busRepository,
            RouteRepository routeRepository,
            TripRepository tripRepository,
            CustomerRepository customerRepository,
            BookingRepository bookingRepository,
            PaymentRepository paymentRepository,
            AuditLogRepository auditLogRepository,
            DtoMapper mapper
    ) {
        this.busRepository = busRepository;
        this.routeRepository = routeRepository;
        this.tripRepository = tripRepository;
        this.customerRepository = customerRepository;
        this.bookingRepository = bookingRepository;
        this.paymentRepository = paymentRepository;
        this.auditLogRepository = auditLogRepository;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public DashboardSummaryDto getDashboardSummary() {
        OffsetDateTime now = OffsetDateTime.now();
        long totalBuses = busRepository.count();
        long activeBuses = busRepository.countByOperationalStatus("ACTIVE");
        long totalRoutes = routeRepository.count();
        long upcomingTrips = tripRepository.countByTripStatusAndDepartureTimeAfter("SCHEDULED", now);
        long totalCustomers = customerRepository.count();
        long totalBookings = bookingRepository.count();
        long confirmedBookings = bookingRepository.countByBookingStatus("CONFIRMED")
                + bookingRepository.countByBookingStatus("COMPLETED");
        long cancelledBookings = bookingRepository.countByBookingStatus("CANCELLED");
        BigDecimal totalRevenue = bookingRepository.sumConfirmedRevenue();

        List<Booking> allBookings = bookingRepository.findAll();
        List<Trip> allTrips = tripRepository.findAll();
        List<Bus> allBuses = busRepository.findAll();

        List<TrendPointDto> bookingTrends = buildDailySeries(allBookings, now.minusDays(14), now.plusDays(1));
        List<TrendPointDto> monthlyRevenue = buildMonthlySeries(allBookings, 6);
        List<RoutePopularityDto> popularRoutes = buildRoutePopularity(allBookings);
        List<BusAvailabilitySummaryDto> busSummary = buildBusUtilization(allBuses, allTrips);

        var recentBookings = bookingRepository.findTop6ByOrderByBookingDateDesc().stream()
                .map(b -> mapper.toBookingDto(b, paymentRepository.findTopByBookingIdOrderByCreatedAtDesc(b.getId()).orElse(null)))
                .toList();

        var upcomingTripsList = tripRepository
                .findTop6ByTripStatusAndDepartureTimeAfterOrderByDepartureTimeAsc("SCHEDULED", now)
                .stream()
                .map(mapper::toTripDto)
                .toList();

        return new DashboardSummaryDto(
                totalBuses,
                activeBuses,
                totalRoutes,
                upcomingTrips,
                totalCustomers,
                totalBookings,
                confirmedBookings,
                cancelledBookings,
                totalRevenue,
                bookingTrends,
                monthlyRevenue,
                popularRoutes,
                recentBookings,
                upcomingTripsList,
                busSummary
        );
    }

    @Transactional(readOnly = true)
    public ReportFilterSummaryDto generateReport(String period, OffsetDateTime from, OffsetDateTime to) {
        OffsetDateTime end = to != null ? to : OffsetDateTime.now().plusDays(1);
        OffsetDateTime start = from != null ? from : switch (period == null ? "MONTHLY" : period.toUpperCase()) {
            case "DAILY" -> end.minusDays(15);
            case "ANNUAL" -> end.minusMonths(12);
            default -> end.minusMonths(6);
        };

        List<Booking> bookings = bookingRepository.findByBookingDateBetweenOrderByBookingDateAsc(start, end);
        long total = bookings.size();
        long confirmed = bookings.stream().filter(b -> "CONFIRMED".equalsIgnoreCase(b.getBookingStatus())).count();
        long cancelled = bookings.stream().filter(b -> "CANCELLED".equalsIgnoreCase(b.getBookingStatus())).count();
        long completed = bookings.stream().filter(b -> "COMPLETED".equalsIgnoreCase(b.getBookingStatus())).count();

        BigDecimal gross = bookings.stream()
                .filter(b -> "CONFIRMED".equalsIgnoreCase(b.getBookingStatus()) || "COMPLETED".equalsIgnoreCase(b.getBookingStatus()))
                .map(Booking::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal refunded = bookings.stream()
                .filter(b -> "CANCELLED".equalsIgnoreCase(b.getBookingStatus()))
                .map(Booking::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<TrendPointDto> series = "DAILY".equalsIgnoreCase(period)
                ? buildDailySeries(bookings, start, end)
                : buildMonthlySeries(bookings, "ANNUAL".equalsIgnoreCase(period) ? 12 : 6);

        List<Trip> allTrips = tripRepository.findAll();
        double avgOccupancy = allTrips.isEmpty() ? 0.0 : allTrips.stream()
                .mapToDouble(t -> ((double) (t.getTotalSeats() - t.getAvailableSeats()) / t.getTotalSeats()) * 100.0)
                .average().orElse(0.0);

        return new ReportFilterSummaryDto(
                period == null ? "MONTHLY" : period.toUpperCase(),
                start,
                end,
                total,
                confirmed,
                cancelled,
                completed,
                gross,
                refunded,
                gross,
                Math.round(avgOccupancy * 10.0) / 10.0,
                series,
                buildRoutePopularity(bookings),
                buildBusUtilization(busRepository.findAll(), allTrips)
        );
    }

    @Transactional(readOnly = true)
    public String exportBookingsCsv(OffsetDateTime from, OffsetDateTime to) {
        OffsetDateTime end = to != null ? to : OffsetDateTime.now().plusDays(1);
        OffsetDateTime start = from != null ? from : end.minusMonths(6);
        List<Booking> bookings = bookingRepository.findByBookingDateBetweenOrderByBookingDateAsc(start, end);

        StringBuilder sb = new StringBuilder();
        sb.append("PNR,BookingDate,CustomerName,CustomerEmail,Route,TripCode,Passengers,BaseFare,Tax,TotalAmount,Status,IsDemo\n");
        for (Booking b : bookings) {
            sb.append(csv(b.getPnr())).append(',')
              .append(csv(b.getBookingDate().toString())).append(',')
              .append(csv(b.getCustomer().getFullName())).append(',')
              .append(csv(b.getCustomer().getEmail())).append(',')
              .append(csv(b.getTrip().getRoute().getSourceCity() + " - " + b.getTrip().getRoute().getDestinationCity())).append(',')
              .append(csv(b.getTrip().getTripCode())).append(',')
              .append(b.getPassengerCount()).append(',')
              .append(b.getBaseFare()).append(',')
              .append(b.getTaxAmount()).append(',')
              .append(b.getTotalAmount()).append(',')
              .append(csv(b.getBookingStatus())).append(',')
              .append(b.isDemo())
              .append('\n');
        }
        return sb.toString();
    }

    public Page<AuditLogDto> getAuditLogs(Pageable pageable) {
        return auditLogRepository.findAllByOrderByCreatedAtDesc(pageable).map(mapper::toAuditLogDto);
    }

    private List<TrendPointDto> buildDailySeries(List<Booking> bookings, OffsetDateTime start, OffsetDateTime end) {
        Map<String, List<Booking>> grouped = new LinkedHashMap<>();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd MMM");
        var cursor = start.atZoneSameInstant(IST).toLocalDate();
        var endDate = end.atZoneSameInstant(IST).toLocalDate();
        while (!cursor.isAfter(endDate)) {
            grouped.put(cursor.format(fmt), new ArrayList<>());
            cursor = cursor.plusDays(1);
        }
        for (Booking b : bookings) {
            String key = b.getBookingDate().atZoneSameInstant(IST).toLocalDate().format(fmt);
            if (grouped.containsKey(key)) {
                grouped.get(key).add(b);
            }
        }
        return grouped.entrySet().stream().map(e -> toTrendPoint(e.getKey(), e.getValue())).toList();
    }

    private List<TrendPointDto> buildMonthlySeries(List<Booking> bookings, int monthsBack) {
        Map<YearMonth, List<Booking>> grouped = new LinkedHashMap<>();
        YearMonth current = YearMonth.now(IST);
        for (int i = monthsBack - 1; i >= 0; i--) {
            grouped.put(current.minusMonths(i), new ArrayList<>());
        }
        for (Booking b : bookings) {
            YearMonth ym = YearMonth.from(b.getBookingDate().atZoneSameInstant(IST));
            if (grouped.containsKey(ym)) {
                grouped.get(ym).add(b);
            }
        }
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MMM yyyy");
        return grouped.entrySet().stream()
                .map(e -> toTrendPoint(e.getKey().format(fmt), e.getValue()))
                .toList();
    }

    private TrendPointDto toTrendPoint(String label, List<Booking> list) {
        long activeCount = list.stream().filter(b -> !"CANCELLED".equalsIgnoreCase(b.getBookingStatus())).count();
        long cancelledCount = list.stream().filter(b -> "CANCELLED".equalsIgnoreCase(b.getBookingStatus())).count();
        BigDecimal revenue = list.stream()
                .filter(b -> "CONFIRMED".equalsIgnoreCase(b.getBookingStatus()) || "COMPLETED".equalsIgnoreCase(b.getBookingStatus()))
                .map(Booking::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new TrendPointDto(label, activeCount, cancelledCount, revenue);
    }

    private List<RoutePopularityDto> buildRoutePopularity(List<Booking> bookings) {
        Map<String, List<Booking>> byRoute = new LinkedHashMap<>();
        for (Booking b : bookings) {
            if ("CANCELLED".equalsIgnoreCase(b.getBookingStatus())) continue;
            byRoute.computeIfAbsent(b.getTrip().getRoute().getRouteCode(), k -> new ArrayList<>()).add(b);
        }
        return byRoute.entrySet().stream()
                .map(e -> {
                    var route = e.getValue().get(0).getTrip().getRoute();
                    long totalBookings = e.getValue().size();
                    long totalPax = e.getValue().stream().mapToLong(Booking::getPassengerCount).sum();
                    BigDecimal rev = e.getValue().stream().map(Booking::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
                    return new RoutePopularityDto(route.getRouteCode(), route.getSourceCity(), route.getDestinationCity(),
                            totalBookings, totalPax, rev);
                })
                .sorted(Comparator.comparingLong(RoutePopularityDto::totalBookings).reversed())
                .limit(6)
                .toList();
    }

    private List<BusAvailabilitySummaryDto> buildBusUtilization(List<Bus> buses, List<Trip> trips) {
        OffsetDateTime now = OffsetDateTime.now();
        return buses.stream().limit(10).map(bus -> {
            List<Trip> busTrips = trips.stream().filter(t -> t.getBus().getId().equals(bus.getId())).toList();
            long upcoming = busTrips.stream()
                    .filter(t -> "SCHEDULED".equalsIgnoreCase(t.getTripStatus()) && t.getDepartureTime().isAfter(now))
                    .count();
            double avgUtil = busTrips.isEmpty() ? 0.0 : busTrips.stream()
                    .mapToDouble(t -> ((double) (t.getTotalSeats() - t.getAvailableSeats()) / t.getTotalSeats()) * 100.0)
                    .average().orElse(0.0);
            return new BusAvailabilitySummaryDto(
                    bus.getId(),
                    bus.getBusCode(),
                    bus.getBusName(),
                    bus.getOperatorName(),
                    bus.getOperationalStatus(),
                    bus.getSeatingCapacity(),
                    upcoming,
                    Math.round(avgUtil * 10.0) / 10.0
            );
        }).toList();
    }

    private String csv(String value) {
        if (value == null) return "\"\"";
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
