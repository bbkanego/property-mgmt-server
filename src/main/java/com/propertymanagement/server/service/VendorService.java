package com.propertymanagement.server.service;

import com.propertymanagement.server.domain.Vendor;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.repository.VendorRepository;
import com.propertymanagement.server.web.dto.CreateVendorRequest;
import com.propertymanagement.server.web.dto.UpdateVendorRequest;
import com.propertymanagement.server.web.dto.VendorResponse;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Vendor registry: contractors are registered here, then assigned to work
 * orders (WorkOrderService) and paid out as expenses (ExpenseService).
 *
 * PATCH updates contact details in place — omitted (null) fields are left
 * unchanged, and a blank name is ignored (name cannot be cleared).
 */
@Service
@Transactional(readOnly = true)
public class VendorService {

    private final VendorRepository vendorRepository;

    public VendorService(VendorRepository vendorRepository) {
        this.vendorRepository = vendorRepository;
    }

    public List<VendorResponse> findAll() {
        return vendorRepository.findAllByOrderByNameAsc().stream()
                .map(VendorResponse::from)
                .toList();
    }

    public VendorResponse find(Long id) {
        return VendorResponse.from(requireVendor(id));
    }

    @Transactional
    public VendorResponse create(CreateVendorRequest request) {
        Vendor vendor = new Vendor(request.name(), request.email(), request.phone());
        return VendorResponse.from(vendorRepository.save(vendor));
    }

    @Transactional
    public VendorResponse update(Long id, UpdateVendorRequest request) {
        Vendor vendor = requireVendor(id);
        if (request.name() != null && !request.name().isBlank()) {
            vendor.setName(request.name());
        }
        if (request.email() != null) {
            vendor.setEmail(request.email());
        }
        if (request.phone() != null) {
            vendor.setPhone(request.phone());
        }
        return VendorResponse.from(vendorRepository.save(vendor));
    }

    private Vendor requireVendor(Long id) {
        return vendorRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Vendor " + id + " not found."));
    }
}
