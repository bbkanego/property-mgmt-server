package com.propertymanagement.server.web;

import com.propertymanagement.server.service.ExpenseService;
import com.propertymanagement.server.web.dto.CreateExpenseRequest;
import com.propertymanagement.server.web.dto.ExpenseResponse;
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
 * Vendor payout endpoints, all protected by JwtAuthenticationFilter:
 *
 *   POST /api/expenses     — record money paid out to a vendor (work order
 *                            optional; expenseDate defaults to today)
 *   GET  /api/expenses     — all expenses, or one work order's payout
 *                            history via ?workOrderId=, or one vendor's
 *                            spend via ?vendorId= (workOrderId wins when
 *                            both are given), newest expense date first
 *   GET  /api/expenses/{id} — one expense
 */
@RestController
@RequestMapping("/api/expenses")
public class ExpenseController {

    private final ExpenseService expenseService;

    public ExpenseController(ExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ExpenseResponse create(@Valid @RequestBody CreateExpenseRequest request) {
        return expenseService.create(request);
    }

    @GetMapping
    public List<ExpenseResponse> findAll(@RequestParam(required = false) Long workOrderId,
                                         @RequestParam(required = false) Long vendorId) {
        return expenseService.findAll(workOrderId, vendorId);
    }

    @GetMapping("/{id}")
    public ExpenseResponse find(@PathVariable Long id) {
        return expenseService.find(id);
    }
}
