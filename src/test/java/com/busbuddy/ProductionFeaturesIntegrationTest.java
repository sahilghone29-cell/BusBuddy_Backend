package com.busbuddy;

import com.busbuddy.dto.auth.AuthDtos.ProfileUpdateRequest;
import com.busbuddy.dto.auth.AuthDtos.RegisterRequest;
import com.busbuddy.dto.auth.AuthDtos.SavedPassengerRequest;
import com.busbuddy.dto.booking.BookingDtos.BookingRequest;
import com.busbuddy.dto.booking.BookingDtos.PassengerRequest;
import com.busbuddy.dto.bus.BusDtos.BusRequest;
import com.busbuddy.dto.payment.PaymentDtos.ManualUpiSubmitRequest;
import com.busbuddy.dto.production.ProductionDtos.CouponRequest;
import com.busbuddy.dto.route.RouteDtos.RouteRequest;
import com.busbuddy.dto.route.RouteDtos.RouteStopRequest;
import com.busbuddy.dto.trip.TripDtos.TripRequest;
import com.busbuddy.entity.Role;
import com.busbuddy.entity.RoleName;
import com.busbuddy.repository.RoleRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductionFeaturesIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RoleRepository roleRepository;
    @Autowired private com.busbuddy.service.BusService busService;
    @Autowired private com.busbuddy.service.RouteService routeService;
    @Autowired private com.busbuddy.service.TripService tripService;

    @BeforeEach
    void ensureRoles() {
        for (RoleName rn : RoleName.values()) {
            roleRepository.findByName(rn).orElseGet(() -> {
                Role r = new Role();
                r.setName(rn);
                r.setDescription(rn.name());
                return roleRepository.save(r);
            });
        }
    }

    @Test
    void manualUpiRemainsPendingVerificationAndProfileSavedPassengersWork() throws Exception {
        // 1. Register Customer
        MvcResult regRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("Aarav Mehta", "aarav.prod@busbuddy.in", "9876511122", "Secret@123", "Mumbai"))))
                .andExpect(status().isCreated())
                .andReturn();
        String custToken = objectMapper.readTree(regRes.getResponse().getContentAsString())
                .path("data").path("token").asText();

        // 2. Update profile & save passenger
        mockMvc.perform(put("/api/profile")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ProfileUpdateRequest("Aarav Mehta", "9876511122", "Pune", "1998-05-14", "hi"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.preferredLanguage").value("hi"));

        mockMvc.perform(post("/api/profile/passengers")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SavedPassengerRequest("Riya Mehta", 24, "FEMALE", "9876511123", "riya@busbuddy.in"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Riya Mehta"));

        // 3. Seed trip + check booking with Manual UPI
        var bus = busService.createBus(new BusRequest(
                "PROD-BUS-1", "MH-01-PR-9901", "Royal Express", "Volvo Multi-Axle", "AC Sleeper",
                "AC", "SLEEPER", 16, List.of("AC", "WiFi"), "ACTIVE"));
        var route = routeService.createRoute(new RouteRequest(
                "PROD-RT-1", "Mumbai", "Nashik", 19.076, 72.8777, 19.9975, 73.7898, 170, 210, "ACTIVE",
                List.of(new RouteStopRequest(1, "Sion", "Mumbai", 19.04, 72.86, 0, true, false),
                        new RouteStopRequest(2, "Nashik CBS", "Nashik", 19.99, 73.78, 210, false, true))));
        var trip = tripService.createTrip(new TripRequest(
                "PROD-TRP-1", bus.id(), route.id(), OffsetDateTime.now().plusDays(2), OffsetDateTime.now().plusDays(2).plusHours(4),
                "Sion", "Nashik CBS", new BigDecimal("700.00"), "SCHEDULED"));
        var seats = tripService.getTripSeats(trip.id());

        MvcResult bookRes = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BookingRequest(
                                trip.id(), null, "Sion", "Nashik CBS",
                                List.of(new PassengerRequest(seats.get(0).id(), "Aarav Mehta", 28, "MALE", "9876511122", "aarav.prod@busbuddy.in")),
                                "MANUAL_UPI", false, null))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.bookingStatus").value("PENDING"))
                .andReturn();

        UUID bookingId = UUID.fromString(objectMapper.readTree(bookRes.getResponse().getContentAsString())
                .path("data").path("id").asText());

        // Submit UTR -> must stay PENDING_VERIFICATION (NEVER auto-confirmed!)
        mockMvc.perform(post("/api/payments/manual-upi")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ManualUpiSubmitRequest(bookingId, "UTR43210987654"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.paymentStatus").value("PENDING_VERIFICATION"));

        // Verify booking status also transitioned to PENDING_VERIFICATION
        mockMvc.perform(get("/api/bookings/" + bookingId)
                        .header("Authorization", "Bearer " + custToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bookingStatus").value("PENDING_VERIFICATION"));

        // Public config exposes manual UPI safely without secrets
        mockMvc.perform(get("/api/public/payments/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.manualUpiId").value("sahilghone29-1@oksbi"))
                .andExpect(jsonPath("$.data.razorpayConfigured").value(false));
    }
}
