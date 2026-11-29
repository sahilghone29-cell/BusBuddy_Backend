package com.busbuddy.dto.dashboard;

import com.busbuddy.dto.booking.BookingDtos.BookingDto;
import com.busbuddy.dto.trip.TripDtos.TripDto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public class DashboardDtos {

    public record TrendPointDto(
            String label,
            long bookingsCount,
            long cancelledCount,
            BigDecimal revenue
    ) {}

    public record RoutePopularityDto(
            String routeCode,
            String sourceCity,
            String destinationCity,
            long totalBookings,
            long totalPassengers,
            BigDecimal totalRevenue
    ) {}

    public record BusAvailabilitySummaryDto(
            UUID busId,
            String busCode,
            String busName,
            String operatorName,
            String operationalStatus,
            int seatingCapacity,
            long upcomingTripsCount,
            double avgUtilizationPercent
    ) {}

    public record DashboardSummaryDto(
            long totalBuses,
            long activeBuses,
            long totalRoutes,
            long upcomingTrips,
            long totalCustomers,
            long totalBookings,
            long confirmedBookings,
            long cancelledBookings,
            BigDecimal totalRevenue,
            List<TrendPointDto> bookingTrends,
            List<TrendPointDto> monthlyRevenue,
            List<RoutePopularityDto> popularRoutes,
            List<BookingDto> recentBookings,
            List<TripDto> upcomingTripsList,
            List<BusAvailabilitySummaryDto> busAvailabilitySummary
    ) {}

    public record ReportFilterSummaryDto(
            String period,
            OffsetDateTime fromDate,
            OffsetDateTime toDate,
            long totalBookings,
            long confirmedBookings,
            long cancelledBookings,
            long completedBookings,
            BigDecimal grossRevenue,
            BigDecimal refundedAmount,
            BigDecimal netRevenue,
            double averageOccupancyPercent,
            List<TrendPointDto> series,
            List<RoutePopularityDto> topRoutes,
            List<BusAvailabilitySummaryDto> busUtilization
    ) {}

    public record AuditLogDto(
            UUID id,
            String actorEmail,
            String actorRole,
            String action,
            String entityType,
            String entityId,
            String details,
            OffsetDateTime createdAt
    ) {}
}
