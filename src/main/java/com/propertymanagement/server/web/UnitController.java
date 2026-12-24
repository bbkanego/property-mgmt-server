package com.propertymanagement.server.web;

import com.propertymanagement.server.service.UnitService;
import com.propertymanagement.server.web.dto.UnitResponse;
import com.propertymanagement.server.web.dto.UpdateUnitStatusRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Unit endpoints (protected by JwtAuthenticationFilter):
 *
 *   PATCH  /api/units/{id}/status — flip occupancy state
 *                                    (VACANT | MAINTENANCE only; OCCUPIED is
 *                                    lease-driven and rejected, VACANT needs
 *                                    no active lease — 409 otherwise);
 *                                    404 when the unit is unknown.
 *   DELETE /api/units/{id}        — 204 once lease history, applications and
 *                                    work orders are gone (409 otherwise);
 *                                    recomputes the property's unit count.
 *
 * Units are created under their property: POST /api/properties/{id}/units.
 */
@RestController
@RequestMapping("/api/units")
public class UnitController {

    private final UnitService unitService;

    public UnitController(UnitService unitService) {
        this.unitService = unitService;
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PatchMapping("/{id}/status")
    public UnitResponse updateStatus(@PathVariable Long id,
                                     @Valid @RequestBody UpdateUnitStatusRequest request) {
        return unitService.updateStatus(id, request);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        unitService.delete(id);
    }
}
