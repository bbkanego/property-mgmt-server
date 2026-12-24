package com.propertymanagement.server.web;

import com.propertymanagement.server.domain.WorkOrderStatus;
import com.propertymanagement.server.service.WorkOrderService;
import com.propertymanagement.server.web.dto.CreateWorkOrderRequest;
import com.propertymanagement.server.web.dto.UpdateWorkOrderStatusRequest;
import com.propertymanagement.server.web.dto.WorkOrderResponse;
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
 * Maintenance endpoints, all protected by JwtAuthenticationFilter:
 *
 *   POST  /api/work-orders            — file a job (always OPEN; property
 *                                       required, unit/vendor/reporter
 *                                       optional, priority defaults MEDIUM)
 *   GET   /api/work-orders            — all jobs, or one property's queue
 *                                       and/or lifecycle slice via
 *                                       ?propertyId= / ?status= (composable),
 *                                       oldest filed first
 *   GET   /api/work-orders/{id}       — one job
 *   PATCH /api/work-orders/{id}/status — move the job along its lifecycle
 *                                       (OPEN → IN_PROGRESS → COMPLETED, or
 *                                       CANCELLED before completion; illegal
 *                                       moves: 409)
 */
@RestController
@RequestMapping("/api/work-orders")
public class WorkOrderController {

    private final WorkOrderService workOrderService;

    public WorkOrderController(WorkOrderService workOrderService) {
        this.workOrderService = workOrderService;
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WorkOrderResponse create(@Valid @RequestBody CreateWorkOrderRequest request) {
        return workOrderService.create(request);
    }

    @GetMapping
    public List<WorkOrderResponse> findAll(@RequestParam(required = false) Long propertyId,
                                           @RequestParam(required = false) WorkOrderStatus status) {
        return workOrderService.findAll(propertyId, status);
    }

    @GetMapping("/{id}")
    public WorkOrderResponse find(@PathVariable Long id) {
        return workOrderService.find(id);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PatchMapping("/{id}/status")
    public WorkOrderResponse updateStatus(@PathVariable Long id,
                                          @Valid @RequestBody UpdateWorkOrderStatusRequest request) {
        return workOrderService.updateStatus(id, request);
    }
}
