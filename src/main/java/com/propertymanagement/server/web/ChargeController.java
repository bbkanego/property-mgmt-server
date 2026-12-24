package com.propertymanagement.server.web;

import com.propertymanagement.server.service.ChargeService;
import com.propertymanagement.server.web.dto.ChargeResponse;
import com.propertymanagement.server.web.dto.CreateChargeRequest;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Accounts-receivable endpoints (the charges owed under lease contracts),
 * all protected by JwtAuthenticationFilter:
 *
 *   POST  /api/charges            — raise a charge under a lease; recurring
 *                                   charges materialize `occurrences` rows
 *                                   on their cadence (201 with every row)
 *   GET   /api/charges            — all charges, or one lease's ledger with
 *                                   ?leaseId=, oldest due date first
 *   GET   /api/charges/overdue    — OPEN charges past due as of today
 *   GET   /api/charges/{id}       — one charge
 *   PATCH /api/charges/{id}/void  — waive an OPEN charge (settled or
 *                                   already-waived charges: 409)
 */
@RestController
@RequestMapping("/api/charges")
public class ChargeController {

    private final ChargeService chargeService;

    public ChargeController(ChargeService chargeService) {
        this.chargeService = chargeService;
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public List<ChargeResponse> create(@Valid @RequestBody CreateChargeRequest request) {
        return chargeService.create(request);
    }

    @GetMapping
    public List<ChargeResponse> findAll(@RequestParam(required = false) Long leaseId) {
        return chargeService.findAll(leaseId);
    }

    @GetMapping("/overdue")
    public List<ChargeResponse> findOverdue() {
        return chargeService.findOverdue();
    }

    @GetMapping("/{id}")
    public ChargeResponse find(@PathVariable Long id) {
        return chargeService.find(id);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PatchMapping("/{id}/void")
    public ChargeResponse voidCharge(@PathVariable Long id) {
        return chargeService.voidCharge(id);
    }
}
