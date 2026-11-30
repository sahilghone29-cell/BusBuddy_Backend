package com.busbuddy;

import com.busbuddy.dto.transit.TransitDtos.GtfsImportResultDto;
import com.busbuddy.dto.trip.TripDtos.TripDto;
import com.busbuddy.entity.IndianCity;
import com.busbuddy.entity.TransitOperator;
import com.busbuddy.repository.IndianCityRepository;
import com.busbuddy.repository.TransitOperatorRepository;
import com.busbuddy.service.GtfsImportService;
import com.busbuddy.service.YaanmitraTransitService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AllIndiaTransitIntegrationTest {

    @Autowired
    private YaanmitraTransitService yaanmitraTransitService;

    @Autowired
    private GtfsImportService gtfsImportService;

    @Autowired
    private IndianCityRepository indianCityRepository;

    @Autowired
    private TransitOperatorRepository transitOperatorRepository;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void parsesYaanmitraListedAndEstimatedBusOptions() throws Exception {
        String sampleJson = """
                {
                  "from": {"id": "mumbai", "name": "Mumbai", "state": "Maharashtra"},
                  "to": {"id": "pune", "name": "Pune", "state": "Maharashtra"},
                  "roadKm": 158,
                  "modes": [
                    {
                      "mode": "bus",
                      "options": [
                        {
                          "mode": "bus",
                          "title": "IntrCity To-Fro",
                          "subtitle": "2+2(37)AC, Seater, Luxury",
                          "depart": "2026-12-01T08:30",
                          "arrive": "2026-12-01T11:15",
                          "durationMin": 165,
                          "price": 399,
                          "fare": "listed",
                          "priceNote": null,
                          "source": {"name": "EaseMyTrip", "url": "https://www.easemytrip.com/bus/mumbai-to-pune-bus-tickets/"},
                          "bookingLinks": [{"label": "EaseMyTrip", "url": "https://www.easemytrip.com/bus/mumbai-to-pune-bus-tickets/"}]
                        },
                        {
                          "mode": "bus",
                          "title": "MSRTC",
                          "subtitle": "Ordinary Express",
                          "depart": "2026-12-01T06:00",
                          "arrive": "2026-12-01T09:10",
                          "durationMin": 190,
                          "price": 155,
                          "fare": "estimated",
                          "priceNote": "Timetable lists no fare · estimated from the distance",
                          "source": {"name": "Bus Timings", "url": "https://bustimings.in/msrtc/mumbai-pune/"},
                          "bookingLinks": [{"label": "Bus Timings", "url": "https://bustimings.in/msrtc/mumbai-pune/"}]
                        }
                      ]
                    }
                  ]
                }
                """;

        List<TripDto> parsed = yaanmitraTransitService.parseYaanmitraBusResponse(sampleJson, "Mumbai", "Pune");
        assertThat(parsed).hasSize(2);

        TripDto listed = parsed.get(0);
        assertThat(listed.sourceType()).isEqualTo("LIVE_EXTERNAL");
        assertThat(listed.fareStatus()).isEqualTo("VERIFIED_LISTED");
        assertThat(listed.fare()).isEqualByComparingTo("399.0");
        assertThat(listed.bus().acType()).isEqualTo("AC");
        assertThat(listed.externalBookingUrl()).contains("easemytrip.com");

        TripDto estimated = parsed.get(1);
        assertThat(estimated.fareStatus()).isEqualTo("ESTIMATED");
        assertThat(estimated.bus().acType()).isEqualTo("NON_AC");
        assertThat(estimated.priceNote()).contains("estimated");
    }

    @Test
    void importsGtfsZipStreamAsStaticSchedulesWithUnpublishedFare() throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            writeZipEntry(zos, "agency.txt", "agency_id,agency_name,agency_url\nKSRTC,Karnataka SRTC,https://ksrtc.in\n");
            writeZipEntry(zos, "stops.txt", "stop_id,stop_name,stop_lat,stop_lon\nS1,Bengaluru Majestic,12.9781,77.5714\nS2,Mysuru Bus Stand,12.3052,76.6552\n");
            writeZipEntry(zos, "routes.txt", "route_id,agency_id,route_short_name,route_long_name\nR1,KSRTC,AIRAVAT,Bengaluru to Mysuru\n");
            writeZipEntry(zos, "trips.txt", "route_id,service_id,trip_id,trip_headsign\nR1,DAILY,T1,Mysuru\n");
            writeZipEntry(zos, "stop_times.txt", "trip_id,arrival_time,departure_time,stop_id,stop_sequence\nT1,07:00:00,07:00:00,S1,1\nT1,10:00:00,10:00:00,S2,2\n");
        }

        GtfsImportResultDto result = gtfsImportService.importGtfsZipStream(
                "ksrtc-test",
                "KSRTC Test Feed",
                "Karnataka",
                "India_GTFS Test Attribution",
                new ByteArrayInputStream(baos.toByteArray()),
                5,
                1
        );

        assertThat(result.routesCreatedOrUpdated()).isEqualTo(1);
        assertThat(result.stopsImported()).isEqualTo(2);
        assertThat(result.tripsImported()).isEqualTo(1);
    }

    @Test
    void publicTransitEndpointsAndVercelCorsPreflightSucceed() throws Exception {
        IndianCity city = new IndianCity();
        city.setCityName("Kochi");
        city.setStateName("Kerala");
        city.setCitySlug("kochi");
        city.setLatitude(9.9312);
        city.setLongitude(76.2673);
        indianCityRepository.save(city);

        TransitOperator op = new TransitOperator();
        op.setOperatorCode("KERALA_RTC");
        op.setOperatorName("Kerala SRTC");
        op.setOperatorCategory("GOVT_RTC");
        op.setStateName("Kerala");
        transitOperatorRepository.save(op);

        mockMvc.perform(get("/api/public/cities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0]").value("Kochi"));

        mockMvc.perform(get("/api/public/operators"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].operatorCode").value("KERALA_RTC"));

        mockMvc.perform(get("/api/public/transit/delhi-live"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.apiKeyConfigured").value(false));

        mockMvc.perform(options("/api/auth/login")
                        .header("Origin", "https://bus-buddy-gamma.vercel.app")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://bus-buddy-gamma.vercel.app"));
    }

    private void writeZipEntry(ZipOutputStream zos, String name, String content) throws Exception {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }
}
