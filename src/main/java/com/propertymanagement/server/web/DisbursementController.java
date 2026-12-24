package com.propertymanagement.server.web;

import com.propertymanagement.server.service.DisbursementService;
import com.propertymanagement.server.web.dto.CreateDisbursementRequest;
import com.propertymanagement.server.web.dto.DisbursementResponse;
import com.propertymanagement.server.web.dto.DisbursementsResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Owner payout endpoints, all protected by JwtAuthenticationFilter:
 *
 *   POST /api/disbursements     — record a payout to an owner (the owner
 *                                 must co-own the property; paidOn defaults
 *                                 to today; the income period is optional)
 *   GET  /api/disbursements     — all disbursements, or one owner's payout
 *                                 history via ?ownerId=, or one property's
 *                                 via ?propertyId= (ownerId wins when both
 *                                 are given), newest paid-on date first
 *   GET  /api/disbursements/{id} — one disbursement
 */
@RestController
@RequestMapping("/api/disbursements")
public class DisbursementController {

    private final DisbursementService disbursementService;

    public DisbursementController(DisbursementService disbursementService) {
        this.disbursementService = disbursementService;
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DisbursementResponse create(@Valid @RequestBody CreateDisbursementRequest request) {
        return disbursementService.create(request);
    }

    @GetMapping
    public DisbursementsResponse findAll(@RequestParam(required = false) Long ownerId,
                                         @RequestParam(required = false) Long propertyId) {
        List<DisbursementResponse> disbursements = disbursementService.findAll(ownerId, propertyId);
        return new DisbursementsResponse(disbursements);
    }

    @GetMapping("/{id}")
    public DisbursementResponse find(@PathVariable Long id) {
        return disbursementService.find(id);
    }
}
