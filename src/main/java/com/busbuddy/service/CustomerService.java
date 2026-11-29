package com.busbuddy.service;

import com.busbuddy.dto.customer.CustomerDtos.CustomerDto;
import com.busbuddy.dto.customer.CustomerDtos.CustomerRequest;
import com.busbuddy.entity.Customer;
import com.busbuddy.exception.ResourceNotFoundException;
import com.busbuddy.mapper.DtoMapper;
import com.busbuddy.repository.BookingRepository;
import com.busbuddy.repository.CustomerRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final BookingRepository bookingRepository;
    private final DtoMapper mapper;
    private final AuditLogService auditLogService;

    public CustomerService(
            CustomerRepository customerRepository,
            BookingRepository bookingRepository,
            DtoMapper mapper,
            AuditLogService auditLogService
    ) {
        this.customerRepository = customerRepository;
        this.bookingRepository = bookingRepository;
        this.mapper = mapper;
        this.auditLogService = auditLogService;
    }

    public Page<CustomerDto> listCustomers(String q, Pageable pageable) {
        return customerRepository.search(q == null ? "" : q.trim(), pageable)
                .map(c -> mapper.toCustomerDto(c, bookingRepository.findByCustomerIdOrderByBookingDateDesc(c.getId()).size()));
    }

    public CustomerDto getCustomer(UUID id) {
        Customer c = findById(id);
        return mapper.toCustomerDto(c, bookingRepository.findByCustomerIdOrderByBookingDateDesc(c.getId()).size());
    }

    @Transactional
    public CustomerDto createCustomer(CustomerRequest req) {
        Customer c = new Customer();
        applyRequest(c, req);
        c.setDemo(false);
        c = customerRepository.save(c);
        auditLogService.log("CUSTOMER_CREATED", "CUSTOMER", c.getId().toString(), "Registered customer: " + c.getEmail());
        return mapper.toCustomerDto(c, 0);
    }

    @Transactional
    public CustomerDto updateCustomer(UUID id, CustomerRequest req) {
        Customer c = findById(id);
        applyRequest(c, req);
        c = customerRepository.save(c);
        auditLogService.log("CUSTOMER_UPDATED", "CUSTOMER", c.getId().toString(), "Updated customer: " + c.getEmail());
        return mapper.toCustomerDto(c, bookingRepository.findByCustomerIdOrderByBookingDateDesc(c.getId()).size());
    }

    @Transactional
    public CustomerDto updateStatus(UUID id, String status) {
        Customer c = findById(id);
        c.setStatus(status.trim().toUpperCase());
        c = customerRepository.save(c);
        auditLogService.log("CUSTOMER_STATUS_UPDATED", "CUSTOMER", c.getId().toString(), "Status set to " + c.getStatus());
        return mapper.toCustomerDto(c, bookingRepository.findByCustomerIdOrderByBookingDateDesc(c.getId()).size());
    }

    private Customer findById(UUID id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found with id: " + id));
    }

    private void applyRequest(Customer c, CustomerRequest req) {
        c.setFullName(req.fullName().trim());
        c.setEmail(req.email().trim().toLowerCase());
        c.setPhone(req.phone().trim());
        c.setAge(req.age());
        c.setGender(req.gender() != null ? req.gender().trim().toUpperCase() : null);
        c.setCity(req.city());
        if (req.status() != null && !req.status().isBlank()) {
            c.setStatus(req.status().trim().toUpperCase());
        }
    }
}
