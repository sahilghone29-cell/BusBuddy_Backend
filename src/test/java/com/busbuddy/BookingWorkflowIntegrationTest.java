package com.busbuddy;

import com.busbuddy.dto.auth.AuthDtos.RegisterRequest;
import com.busbuddy.dto.booking.BookingDtos.BookingDto;
import com.busbuddy.dto.booking.BookingDtos.BookingRequest;
import com.busbuddy.dto.booking.BookingDtos.CancelBookingRequest;
import com.busbuddy.dto.booking.BookingDtos.PassengerRequest;
import com.busbuddy.dto.bus.BusDtos.BusDto;
import com.busbuddy.dto.bus.BusDtos.BusRequest;
import com.busbuddy.dto.route.RouteDtos.RouteDto;
import com.busbuddy.dto.route.RouteDtos.RouteRequest;
import com.busbuddy.dto.route.RouteDtos.RouteStopRequest;
import com.busbuddy.dto.trip.TripDtos.SeatDto;
import com.busbuddy.dto.trip.TripDtos.TripDto;
import com.busbuddy.dto.trip.TripDtos.TripRequest;
import com.busbuddy.entity.Role;
import com.busbuddy.entity.RoleName;
import com.busbuddy.entity.User;
import com.busbuddy.exception.BusinessRuleException;
import com.busbuddy.exception.SeatConflictException;
import com.busbuddy.repository.RoleRepository;
import com.busbuddy.repository.UserRepository;
import com.busbuddy.security.CustomUserDetails;
import com.busbuddy.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class BookingWorkflowIntegrationTest {

    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private AuthService authService;
    @Autowired private BusService busService;
    @Autowired private RouteService routeService;
    @Autowired private TripService tripService;
    @Autowired private BookingService bookingService;
    @Autowired private DashboardReportService dashboardReportService;

    private CustomUserDetails customerPrincipal;

    @BeforeEach
    void setup() {
        for (RoleName rn : RoleName.values()) {
            roleRepository.findByName(rn).orElseGet(() -> {
                Role r = new Role();
                r.setName(rn);
                return roleRepository.save(r);
            });
        }
        User cust = userRepository.findByEmailIgnoreCase("flow.cust@busbuddy.demo").orElseGet(() -> {
            authService.register(new RegisterRequest("Flow Customer", "flow.cust@busbuddy.demo", "9876543219", "Pass@123", "Mumbai"));
            return userRepository.findByEmailIgnoreCase("flow.cust@busbuddy.demo").orElseThrow();
        });
        customerPrincipal = new CustomUserDetails(cust);
    }

    @Test
    void endToEndBusRouteTripBookingDuplicateSeatPreventionCancellationAndReport() {
        BusDto bus = busService.createBus(new BusRequest(
                "TEST-BUS-01", "MH-01-TS-9001", "Test Operator (Demo)", "Test Sleeper",
                "AC Sleeper", "AC", "SLEEPER", 20, List.of("WiFi", "Charging"), "ACTIVE"
        ));
        assertNotNull(bus.id());

        RouteDto route = routeService.createRoute(new RouteRequest(
                "TEST-RT-01", "Mumbai", "Pune", 19.0760, 72.8777, 18.5204, 73.8567,
                150, 210, "ACTIVE",
                List.of(new RouteStopRequest(1, "Dadar", "Mumbai", 19.0176, 72.8562, 0, true, false))
        ));
        assertNotNull(route.id());

        OffsetDateTime dep = OffsetDateTime.now().plusDays(2);
        OffsetDateTime arr = dep.plusHours(4);
        TripDto trip = tripService.createTrip(new TripRequest(
                "TEST-TRP-01", bus.id(), route.id(), dep, arr,
                "Dadar,Vashi", "Wakad,Swargate", new BigDecimal("600.00"), "SCHEDULED"
        ));
        assertEquals(20, trip.availableSeats());

        // Overlapping trip on the same bus must fail
        assertThrows(BusinessRuleException.class, () -> tripService.createTrip(new TripRequest(
                "TEST-TRP-OVERLAP", bus.id(), route.id(), dep.plusHours(1), arr.plusHours(1),
                "Dadar", "Swargate", new BigDecimal("600.00"), "SCHEDULED"
        )));

        // Search and seat availability
        List<TripDto> searchRes = tripService.searchTrips("Mumbai", "Pune", null, 1, "AC", null, null, null, null, null, "price");
        assertTrue(searchRes.stream().anyMatch(t -> t.id().equals(trip.id())));

        List<SeatDto> seats = tripService.getTripSeats(trip.id());
        assertEquals(20, seats.size());
        SeatDto firstSeat = seats.get(0);

        // Successful booking
        BookingDto booking = bookingService.createBooking(new BookingRequest(
                trip.id(), null, "Dadar", "Swargate",
                List.of(new PassengerRequest(firstSeat.id(), "Flow Customer", 25, "MALE", "9876543219", "flow.cust@busbuddy.demo")),
                "DEMO_UPI", true
        ), customerPrincipal);

        assertNotNull(booking.pnr());
        assertEquals("CONFIRMED", booking.bookingStatus());
        assertEquals(19, tripService.getTripAvailability(trip.id()).availableSeats());

        // Duplicate seat booking must throw SeatConflictException
        assertThrows(SeatConflictException.class, () -> bookingService.createBooking(new BookingRequest(
                trip.id(), null, "Dadar", "Swargate",
                List.of(new PassengerRequest(firstSeat.id(), "Second Person", 28, "FEMALE", "9876543218", "second@busbuddy.demo")),
                "DEMO_UPI", true
        ), customerPrincipal));

        // Revenue report reflects confirmed booking
        var report = dashboardReportService.generateReport("MONTHLY", null, null);
        assertTrue(report.grossRevenue().compareTo(BigDecimal.ZERO) > 0);

        // Cancellation releases seat and refunds demo payment
        BookingDto cancelled = bookingService.cancelBooking(booking.id(), new CancelBookingRequest("Plan changed"), customerPrincipal);
        assertEquals("CANCELLED", cancelled.bookingStatus());
        assertEquals("REFUNDED", cancelled.payment().paymentStatus());
        assertEquals(20, tripService.getTripAvailability(trip.id()).availableSeats());
    }
}
