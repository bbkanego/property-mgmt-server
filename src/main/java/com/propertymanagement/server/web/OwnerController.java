package com.propertymanagement.server.web;

import com.propertymanagement.server.service.OwnerService;
import com.propertymanagement.server.web.dto.CreateOwnerRequest;
import com.propertymanagement.server.web.dto.OwnerResponse;
import com.propertymanagement.server.web.dto.UpdateOwnerRequest;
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
 * Owner registry endpoints (portfolio onboarding), all protected by
 * JwtAuthenticationFilter:
 *
 *   POST  /api/owners      — register an owner (name required; email/phone optional)
 *   GET   /api/owners      — list all owners, name-ordered
 *   GET   /api/owners/{id} — one owner; 404 when unknown
 *   PATCH /api/owners/{id} — update contact details (omitted fields unchanged)
 */
@RestController
@RequestMapping("/api/owners")
public class OwnerController {

    private final OwnerService ownerService;

    public OwnerController(OwnerService ownerService) {
        this.ownerService = ownerService;
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OwnerResponse create(@Valid @RequestBody CreateOwnerRequest request) {
        return ownerService.create(request);
    }

    @GetMapping
    public List<OwnerResponse> findAll() {
        return ownerService.findAll();
    }

    @GetMapping("/{id}")
    public OwnerResponse find(@PathVariable Long id) {
        return ownerService.find(id);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PatchMapping("/{id}")
    public OwnerResponse update(@PathVariable Long id, @Valid @RequestBody UpdateOwnerRequest request) {
        return ownerService.update(id, request);
    }
}
