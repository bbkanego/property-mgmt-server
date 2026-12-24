package com.propertymanagement.server.web;

import com.propertymanagement.server.service.PropertyService;
import com.propertymanagement.server.service.UnitService;
import com.propertymanagement.server.web.dto.CreatePropertyRequest;
import com.propertymanagement.server.web.dto.CreateUnitRequest;
import com.propertymanagement.server.web.dto.PropertyDetailResponse;
import com.propertymanagement.server.web.dto.PropertiesResponse;
import com.propertymanagement.server.web.dto.UnitResponse;
import com.propertymanagement.server.web.dto.UnitsResponse;
import com.propertymanagement.server.web.dto.UpdatePropertyRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Property endpoints (portfolio onboarding), all protected by
 * JwtAuthenticationFilter:
 *
 *   GET    /api/properties            — the dashboard list (unchanged envelope contract)
 *   POST   /api/properties            — onboard a property (owners linked by id)
 *   GET    /api/properties/{id}       — one property, including owner details
 *   PATCH  /api/properties/{id}       — update name/address/status/owners
 *   DELETE /api/properties/{id}       — 204 once the property is empty of units
 *   GET    /api/properties/{id}/units — the property's units, unit-number ordered
 *   POST   /api/properties/{id}/units — add another unit (409 on duplicate unit number)
 */
@RestController
@RequestMapping("/api/properties")
public class PropertyController {

    private final PropertyService propertyService;
    private final UnitService unitService;

    public PropertyController(PropertyService propertyService, UnitService unitService) {
        this.propertyService = propertyService;
        this.unitService = unitService;
    }

    @GetMapping
    public PropertiesResponse findAll() {
        return new PropertiesResponse(propertyService.findAll());
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PropertyDetailResponse create(@Valid @RequestBody CreatePropertyRequest request) {
        return propertyService.create(request);
    }

    @GetMapping("/{id}")
    public PropertyDetailResponse find(@PathVariable Long id) {
        return propertyService.find(id);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PatchMapping("/{id}")
    public PropertyDetailResponse update(@PathVariable Long id,
                                         @Valid @RequestBody UpdatePropertyRequest request) {
        return propertyService.update(id, request);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        propertyService.delete(id);
    }

    @GetMapping("/{id}/units")
    public UnitsResponse units(@PathVariable Long id) {
        return unitService.findByProperty(id);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PostMapping("/{id}/units")
    @ResponseStatus(HttpStatus.CREATED)
    public UnitResponse addUnit(@PathVariable Long id, @Valid @RequestBody CreateUnitRequest request) {
        return unitService.create(id, request);
    }
}
