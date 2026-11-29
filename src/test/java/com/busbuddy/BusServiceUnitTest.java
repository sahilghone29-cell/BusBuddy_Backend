package com.busbuddy;

import com.busbuddy.entity.Bus;
import com.busbuddy.exception.BusinessRuleException;
import com.busbuddy.mapper.DtoMapper;
import com.busbuddy.repository.BusRepository;
import com.busbuddy.repository.TripRepository;
import com.busbuddy.service.AuditLogService;
import com.busbuddy.service.BusService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BusServiceUnitTest {

    @Mock private BusRepository busRepository;
    @Mock private TripRepository tripRepository;
    @Mock private AuditLogService auditLogService;
    @Spy private DtoMapper mapper = new DtoMapper();

    @InjectMocks private BusService busService;

    @Test
    void deleteBusWithAssignedTripsThrowsBusinessRuleException() {
        UUID busId = UUID.randomUUID();
        Bus bus = new Bus();
        bus.setId(busId);
        bus.setBusCode("BB-BUS-999");

        when(busRepository.findById(busId)).thenReturn(Optional.of(bus));
        when(tripRepository.existsByBusId(busId)).thenReturn(true);

        assertThrows(BusinessRuleException.class, () -> busService.deleteBus(busId));
        verify(busRepository, never()).delete(any());
    }
}
