package com.propertymanagement.server.web;

import com.propertymanagement.server.service.LeaseService;
import com.propertymanagement.server.web.dto.CreateLeaseRequest;
import com.propertymanagement.server.web.dto.LeaseResponse;
import com.propertymanagement.server.web.dto.RenewLeaseRequest;
import com.propertymanagement.server.web.dto.TerminateLeaseRequest;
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
 * Lease contract endpoints (the "sign the lease" step), all protected by
 * JwtAuthenticationFilter:
 *
 *   POST  /api/leases             — sign a lease on a unit (overlaps and
 *                                   maintenance units rejected with 409;
 *                                   rent defaults to the unit's monthly
 *                                   rent, deposit to one month, 0 waives)
 *   GET   /api/leases             — all contracts, newest first
 *   GET   /api/leases/{id}        — one contract, tenants embedded
 *   PATCH /api/leases/{id}/terminate — close the active lease at endDate
 *                                   (today by default) and free the unit
 *   PATCH /api/leases/{id}/renew  — close the current contract and open a
 *                                   successor (rent/tenants roll over, no
 *                                   new deposit charge); 201 with the
 *                                   successor lease
 */
@RestController
@RequestMapping("/api/leases")
public class LeaseController {

    private final LeaseService leaseService;

    public LeaseController(LeaseService leaseService) {
        this.leaseService = leaseService;
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public LeaseResponse create(@Valid @RequestBody CreateLeaseRequest request) {
        return leaseService.create(request);
    }

    @GetMapping
    public List<LeaseResponse> findAll() {
        return leaseService.findAll();
    }

    @GetMapping("/{id}")
    public LeaseResponse find(@PathVariable Long id) {
        return leaseService.find(id);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PatchMapping("/{id}/terminate")
    public LeaseResponse terminate(@PathVariable Long id,
                                   @Valid @RequestBody(required = false) TerminateLeaseRequest request) {
        return leaseService.terminate(id, request == null ? new TerminateLeaseRequest(null) : request);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PatchMapping("/{id}/renew")
    @ResponseStatus(HttpStatus.CREATED)
    public LeaseResponse renew(@PathVariable Long id,
                               @Valid @RequestBody(required = false) RenewLeaseRequest request) {
        return leaseService.renew(id, request == null ? new RenewLeaseRequest(null, null, null, null) : request);
    }
}
