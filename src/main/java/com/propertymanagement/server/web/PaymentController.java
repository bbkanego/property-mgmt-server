package com.propertymanagement.server.web;

import com.propertymanagement.server.service.PaymentService;
import com.propertymanagement.server.web.dto.CreatePaymentRequest;
import com.propertymanagement.server.web.dto.PaymentResponse;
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
 * Cash-received endpoints (the payments logged under lease contracts),
 * all protected by JwtAuthenticationFilter:
 *
 *   POST  /api/payments           — record money received; chargeIds names
 *                                   the charges the payment settles (they
 *                                   must belong to this lease and be OPEN,
 *                                   the amount must cover their total, and
 *                                   they flip to PAID in this transaction);
 *                                   omit chargeIds for a stand-alone payment
 *   GET   /api/payments           — all payments, newest first; ?leaseId=
 *                                   narrows to one lease, ?chargeId= to the
 *                                   settlement history of one charge
 *   GET   /api/payments/{id}      — one payment, settled charges embedded
 */
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse create(@Valid @RequestBody CreatePaymentRequest request) {
        return paymentService.create(request);
    }

    @GetMapping
    public List<PaymentResponse> findAll(@RequestParam(required = false) Long leaseId,
                                         @RequestParam(required = false) Long chargeId) {
        return paymentService.findAll(leaseId, chargeId);
    }

    @GetMapping("/{id}")
    public PaymentResponse find(@PathVariable Long id) {
        return paymentService.find(id);
    }
}
