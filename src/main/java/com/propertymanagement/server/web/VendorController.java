package com.propertymanagement.server.web;

import com.propertymanagement.server.service.VendorService;
import com.propertymanagement.server.web.dto.CreateVendorRequest;
import com.propertymanagement.server.web.dto.UpdateVendorRequest;
import com.propertymanagement.server.web.dto.VendorResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Vendor registry endpoints (maintenance onboarding), all protected by
 * JwtAuthenticationFilter:
 *
 *   POST  /api/vendors     — register a contractor
 *   GET   /api/vendors     — all vendors, name order
 *   GET   /api/vendors/{id} — one vendor
 *   PATCH /api/vendors/{id} — update contact details in place (omitted
 *                             fields unchanged)
 */
@RestController
@RequestMapping("/api/vendors")
public class VendorController {

    private final VendorService vendorService;

    public VendorController(VendorService vendorService) {
        this.vendorService = vendorService;
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public VendorResponse create(@Valid @RequestBody CreateVendorRequest request) {
        return vendorService.create(request);
    }

    @GetMapping
    public List<VendorResponse> findAll() {
        return vendorService.findAll();
    }

    @GetMapping("/{id}")
    public VendorResponse find(@PathVariable Long id) {
        return vendorService.find(id);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PatchMapping("/{id}")
    public VendorResponse update(@PathVariable Long id,
                                 @Valid @RequestBody UpdateVendorRequest request) {
        return vendorService.update(id, request);
    }
}
