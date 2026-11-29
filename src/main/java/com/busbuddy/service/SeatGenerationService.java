package com.busbuddy.service;

import com.busbuddy.entity.Bus;
import com.busbuddy.entity.Seat;
import com.busbuddy.entity.Trip;
import com.busbuddy.repository.SeatRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Service
public class SeatGenerationService {

    private final SeatRepository seatRepository;

    public SeatGenerationService(SeatRepository seatRepository) {
        this.seatRepository = seatRepository;
    }

    public List<Seat> generateSeatsForTrip(Trip trip) {
        Bus bus = trip.getBus();
        int capacity = bus.getSeatingCapacity();
        String layout = bus.getSeatLayoutType();
        BigDecimal baseFare = trip.getFare();

        List<Seat> seats = new ArrayList<>();
        if ("SLEEPER".equalsIgnoreCase(layout)) {
            int lowerCount = (int) Math.ceil(capacity / 2.0);
            int upperCount = capacity - lowerCount;
            buildDeck(seats, trip, "LOWER", "SLEEPER_LOWER", lowerCount, 3, baseFare);
            buildDeck(seats, trip, "UPPER", "SLEEPER_UPPER", upperCount, 3, baseFare.add(new BigDecimal("100.00")));
        } else if ("SEATER_SLEEPER".equalsIgnoreCase(layout)) {
            int lowerCount = (int) Math.ceil(capacity * 0.6);
            int upperCount = capacity - lowerCount;
            buildDeck(seats, trip, "LOWER", "SEATER", lowerCount, 4, baseFare);
            buildDeck(seats, trip, "UPPER", "SLEEPER_UPPER", upperCount, 3, baseFare.add(new BigDecimal("150.00")));
        } else {
            buildDeck(seats, trip, "LOWER", "SEATER", capacity, 4, baseFare);
        }

        return seatRepository.saveAll(seats);
    }

    private void buildDeck(
            List<Seat> seats,
            Trip trip,
            String deck,
            String seatType,
            int count,
            int colsPerRow,
            BigDecimal fare
    ) {
        String prefix = "UPPER".equals(deck) ? "U" : "L";
        for (int i = 0; i < count; i++) {
            int row = (i / colsPerRow) + 1;
            int col = (i % colsPerRow) + 1;
            Seat seat = new Seat();
            seat.setTrip(trip);
            seat.setSeatNumber(prefix + (i + 1));
            seat.setSeatType(seatType);
            seat.setDeck(deck);
            seat.setRowNo(row);
            seat.setColNo(col);
            seat.setWindow(col == 1 || col == colsPerRow);
            seat.setFare(fare);
            seat.setStatus("AVAILABLE");
            seats.add(seat);
        }
    }
}
