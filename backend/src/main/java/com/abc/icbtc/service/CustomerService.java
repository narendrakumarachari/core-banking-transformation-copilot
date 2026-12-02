package com.abc.icbtc.service;

import com.abc.icbtc.domain.Customer;
import com.abc.icbtc.repository.CustomerRepository;
import com.abc.icbtc.web.dto.CreateCustomerRequest;
import com.abc.icbtc.web.dto.CustomerResponse;
import java.util.NoSuchElementException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Customer read/write operations. All data is synthetic demo data. */
@Service
public class CustomerService {

    private final CustomerRepository customers;

    public CustomerService(CustomerRepository customers) {
        this.customers = customers;
    }

    public Page<CustomerResponse> list(Pageable pageable) {
        return customers.findAll(pageable).map(CustomerService::toResponse);
    }

    public CustomerResponse get(Long id) {
        return toResponse(findById(id));
    }

    public Customer findById(Long id) {
        return customers.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Customer not found: " + id));
    }

    @Transactional
    public CustomerResponse create(CreateCustomerRequest request) {
        if (customers.existsByEmail(request.email())) {
            throw new IllegalArgumentException("A customer with this email already exists");
        }
        Customer.CustomerType type = parseType(request.type());
        String number = "CUST-" + (1000 + customers.count() + 1);
        Customer customer = new Customer(number, request.firstName(), request.lastName(),
                request.email(), request.phone(), request.dateOfBirth(), request.address(), type);
        return toResponse(customers.save(customer));
    }

    /**
     * KYC workflow transition. Validated state machine:
     * NOT_STARTED → IN_PROGRESS → VERIFIED or FAILED; FAILED may return
     * to IN_PROGRESS for a re-attempt; VERIFIED is terminal. Any other
     * transition is rejected with 400. A move to the current state is a
     * no-op that returns the customer unchanged.
     */
    @Transactional
    public CustomerResponse updateKyc(Long id, String rawStatus) {
        Customer customer = findById(id);
        Customer.KycStatus target = parseKycStatus(rawStatus);
        Customer.KycStatus current = customer.getKycStatus();
        if (target == current) {
            return toResponse(customer);
        }
        boolean allowed = switch (current) {
            case NOT_STARTED -> target == Customer.KycStatus.IN_PROGRESS;
            case IN_PROGRESS -> target == Customer.KycStatus.VERIFIED
                    || target == Customer.KycStatus.FAILED;
            case FAILED -> target == Customer.KycStatus.IN_PROGRESS;
            case VERIFIED -> false;
        };
        if (!allowed) {
            throw new IllegalArgumentException(
                    "Invalid KYC transition: " + current + " → " + target);
        }
        customer.setKycStatus(target);
        return toResponse(customers.save(customer));
    }

    private Customer.KycStatus parseKycStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("KYC status is required");
        }
        try {
            return Customer.KycStatus.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unknown KYC status: " + raw);
        }
    }

    private Customer.CustomerType parseType(String raw) {
        if (raw == null || raw.isBlank()) {
            return Customer.CustomerType.INDIVIDUAL;
        }
        try {
            return Customer.CustomerType.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unknown customer type: " + raw);
        }
    }

    public static CustomerResponse toResponse(Customer c) {
        return new CustomerResponse(c.getId(), c.getCustomerNumber(), c.getFirstName(),
                c.getLastName(), c.getFullName(), c.getEmail(), c.getPhone(),
                c.getDateOfBirth(), c.getAddress(), c.getType().name(),
                c.getStatus().name(), c.getKycStatus().name(), c.getCreatedAt());
    }
}
