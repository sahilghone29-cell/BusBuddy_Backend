package com.busbuddy.service;

import com.busbuddy.dto.bus.BusDtos.BusDto;
import com.busbuddy.dto.bus.BusDtos.BusRequest;
import com.busbuddy.entity.Bus;
import com.busbuddy.exception.BusinessRuleException;
import com.busbuddy.exception.ResourceNotFoundException;
import com.busbuddy.mapper.DtoMapper;
import com.busbuddy.repository.BusRepository;
import com.busbuddy.repository.TripRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class BusService {

    private final BusRepository busRepository;
    private final TripRepository tripRepository;
    private final DtoMapper mapper;
    private final AuditLogService auditLogService;

    public BusService(
            BusRepository busRepository,
            TripRepository tripRepository,
            DtoMapper mapper,
            AuditLogService auditLogService
    ) {
        this.busRepository = busRepository;
        this.tripRepository = tripRepository;
        this.mapper = mapper;
        this.auditLogService = auditLogService;
    }

    public Page<BusDto> listBuses(String q, String status, Pageable pageable) {
        return busRepository.search(q == null ? "" : q.trim(), status == null ? "" : status.trim(), pageable)
                .map(mapper::toBusDto);
    }

    public BusDto getBus(UUID id) {
        return mapper.toBusDto(findById(id));
    }

    @Transactional
    public BusDto createBus(BusRequest req) {
        if (busRepository.existsByBusCodeIgnoreCase(req.busCode().trim())) {
            throw new BusinessRuleException("Bus code already exists: " + req.busCode());
        }
        if (busRepository.existsByRegistrationNumberIgnoreCase(req.registrationNumber().trim())) {
            throw new BusinessRuleException("Registration number already exists: " + req.registrationNumber());
        }

        Bus bus = new Bus();
        applyRequest(bus, req);
        bus.setDemo(false);
        bus = busRepository.save(bus);

        auditLogService.log("BUS_CREATED", "BUS", bus.getId().toString(),
                "Created bus " + bus.getBusCode() + " (" + bus.getRegistrationNumber() + ")");
        return mapper.toBusDto(bus);
    }

    @Transactional
    public BusDto updateBus(UUID id, BusRequest req) {
        Bus bus = findById(id);
        if (!bus.getBusCode().equalsIgnoreCase(req.busCode().trim())
                && busRepository.existsByBusCodeIgnoreCase(req.busCode().trim())) {
            throw new BusinessRuleException("Bus code already exists: " + req.busCode());
        }
        if (!bus.getRegistrationNumber().equalsIgnoreCase(req.registrationNumber().trim())
                && busRepository.existsByRegistrationNumberIgnoreCase(req.registrationNumber().trim())) {
            throw new BusinessRuleException("Registration number already exists: " + req.registrationNumber());
        }

        applyRequest(bus, req);
        bus = busRepository.save(bus);
        auditLogService.log("BUS_UPDATED", "BUS", bus.getId().toString(), "Updated bus " + bus.getBusCode());
        return mapper.toBusDto(bus);
    }

    @Transactional
    public BusDto deactivateBus(UUID id) {
        Bus bus = findById(id);
        bus.setOperationalStatus("INACTIVE");
        bus = busRepository.save(bus);
        auditLogService.log("BUS_DEACTIVATED", "BUS", bus.getId().toString(), "Deactivated bus " + bus.getBusCode());
        return mapper.toBusDto(bus);
    }

    @Transactional
    public void deleteBus(UUID id) {
        Bus bus = findById(id);
        if (tripRepository.existsByBusId(id)) {
            throw new BusinessRuleException("Cannot delete bus with assigned trips. Deactivate the bus instead.");
        }
        busRepository.delete(bus);
        auditLogService.log("BUS_DELETED", "BUS", id.toString(), "Deleted bus " + bus.getBusCode());
    }

    private Bus findById(UUID id) {
        return busRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Bus not found with id: " + id));
    }

    private void applyRequest(Bus bus, BusRequest req) {
        bus.setBusCode(req.busCode().trim().toUpperCase());
        bus.setRegistrationNumber(req.registrationNumber().trim().toUpperCase());
        bus.setOperatorName(req.operatorName().trim());
        bus.setBusName(req.busName().trim());
        bus.setBusType(req.busType().trim());
        bus.setAcType(req.acType().trim().toUpperCase());
        bus.setSeatLayoutType(req.seatLayoutType().trim().toUpperCase());
        bus.setSeatingCapacity(req.seatingCapacity());
        bus.setAmenities(req.amenities() == null ? "" : String.join(",", req.amenities()));
        if (req.operationalStatus() != null && !req.operationalStatus().isBlank()) {
            bus.setOperationalStatus(req.operationalStatus().trim().toUpperCase());
        }
    }
}
