package com.propertymanagement.server.service;

import com.propertymanagement.server.domain.Property;
import com.propertymanagement.server.domain.Tenant;
import com.propertymanagement.server.domain.Unit;
import com.propertymanagement.server.domain.Vendor;
import com.propertymanagement.server.domain.WorkOrder;
import com.propertymanagement.server.domain.WorkOrderPriority;
import com.propertymanagement.server.domain.WorkOrderStatus;
import com.propertymanagement.server.exception.ConflictException;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.repository.PropertyRepository;
import com.propertymanagement.server.repository.TenantRepository;
import com.propertymanagement.server.repository.UnitRepository;
import com.propertymanagement.server.repository.VendorRepository;
import com.propertymanagement.server.repository.WorkOrderRepository;
import com.propertymanagement.server.web.dto.CreateWorkOrderRequest;
import com.propertymanagement.server.web.dto.UpdateWorkOrderStatusRequest;
import com.propertymanagement.server.web.dto.WorkOrderResponse;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Maintenance lifecycle: jobs are filed against a property (optionally a
 * unit — NULL means common area — and optionally a vendor and the reporting
 * tenant), then move OPEN → IN_PROGRESS → COMPLETED, or are abandoned as
 * CANCELLED before completion.
 *
 * Rules enforced here (the schema only enforces column constraints):
 *   - A filed job is always OPEN; priority defaults to MEDIUM. Status is
 *     never set at filing time — the lifecycle is PATCH-driven.
 *   - An optional unit must belong to the job's property.
 *   - COMPLETED and CANCELLED are terminal: no further transitions.
 *     Completing stamps completedAt; backward moves (IN_PROGRESS → OPEN)
 *     and no-op moves (same status) are conflicts, never silent no-ops.
 */
@Service
@Transactional(readOnly = true)
public class WorkOrderService {

    /** Lifecycle transition table: from → the statuses it may move to. */
    private static final Map<WorkOrderStatus, Set<WorkOrderStatus>> ALLOWED =
            new EnumMap<>(WorkOrderStatus.class);

    static {
        ALLOWED.put(WorkOrderStatus.OPEN,
                Set.of(WorkOrderStatus.IN_PROGRESS,
                        WorkOrderStatus.COMPLETED,
                        WorkOrderStatus.CANCELLED));
        ALLOWED.put(WorkOrderStatus.IN_PROGRESS,
                Set.of(WorkOrderStatus.COMPLETED,
                        WorkOrderStatus.CANCELLED));
        // COMPLETED and CANCELLED are terminal — no outgoing transitions.
    }

    private final WorkOrderRepository workOrderRepository;
    private final PropertyRepository propertyRepository;
    private final UnitRepository unitRepository;
    private final VendorRepository vendorRepository;
    private final TenantRepository tenantRepository;

    public WorkOrderService(WorkOrderRepository workOrderRepository,
                            PropertyRepository propertyRepository,
                            UnitRepository unitRepository,
                            VendorRepository vendorRepository,
                            TenantRepository tenantRepository) {
        this.workOrderRepository = workOrderRepository;
        this.propertyRepository = propertyRepository;
        this.unitRepository = unitRepository;
        this.vendorRepository = vendorRepository;
        this.tenantRepository = tenantRepository;
    }

    /**
     * All work orders, or one property's queue and/or lifecycle slice via
     * ?propertyId= / ?status= (composable, charge-style single filters),
     * oldest filed first.
     */
    @Transactional(readOnly = true)
    public List<WorkOrderResponse> findAll(Long propertyId, WorkOrderStatus status) {
        List<WorkOrder> workOrders;
        if (propertyId != null && status != null) {
            workOrders = workOrderRepository.findByPropertyIdAndStatus(propertyId, status);
        } else if (propertyId != null) {
            workOrders = workOrderRepository.findByPropertyId(propertyId);
        } else if (status != null) {
            workOrders = workOrderRepository.findByStatus(status);
        } else {
            workOrders = workOrderRepository.findAll();
        }
        return workOrders.stream()
                .sorted(Comparator.comparing(WorkOrder::getId))
                .map(WorkOrderResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public WorkOrderResponse find(Long id) {
        return WorkOrderResponse.from(requireWorkOrder(id));
    }

    /**
     * Files a maintenance job. The property is required; unit/vendor/reporter
     * are optional (a vendor may be assigned later, management-filed jobs have
     * no reporter, and a NULL unit marks a common-area job). Priority defaults
     * to MEDIUM; the job is always filed OPEN.
     */
    @Transactional
    public WorkOrderResponse create(CreateWorkOrderRequest request) {
        Property property = requireProperty(request.propertyId());
        Unit unit = null;
        if (request.unitId() != null) {
            unit = requireUnit(request.unitId());
            if (!unit.getProperty().getId().equals(property.getId())) {
                throw new ConflictException(
                        "Unit " + request.unitId() + " belongs to property "
                        + unit.getProperty().getId() + ", not property " + request.propertyId() + ".");
            }
        }
        Vendor vendor = request.vendorId() == null ? null : requireVendor(request.vendorId());
        Tenant reportedBy = request.reportedByTenantId() == null
                ? null
                : requireTenant(request.reportedByTenantId());
        WorkOrderPriority priority = request.priority() == null
                ? WorkOrderPriority.MEDIUM
                : request.priority();
        WorkOrder workOrder = new WorkOrder(property, request.title(),
                request.description(), priority);
        workOrder.setUnit(unit);
        workOrder.setVendor(vendor);
        workOrder.setReportedBy(reportedBy);
        return WorkOrderResponse.from(workOrderRepository.save(workOrder));
    }

    /**
     * Moves a job along its lifecycle. Forward moves follow OPEN →
     * IN_PROGRESS → COMPLETED, or the job is abandoned as CANCELLED before
     * completion; completing stamps completedAt. Terminal states, no-op
     * moves and backward moves are conflicts.
     */
    @Transactional
    public WorkOrderResponse updateStatus(Long id, UpdateWorkOrderStatusRequest request) {
        WorkOrder workOrder = requireWorkOrder(id);
        WorkOrderStatus target = WorkOrderStatus.valueOf(request.status());
        WorkOrderStatus current = workOrder.getStatus();
        if (current == WorkOrderStatus.COMPLETED || current == WorkOrderStatus.CANCELLED) {
            throw new ConflictException(
                    "Work order " + id + " is " + current
                    + "; completed and cancelled jobs are terminal.");
        }
        if (target == current) {
            throw new ConflictException(
                    "Work order " + id + " is already " + current + ".");
        }
        if (!ALLOWED.get(current).contains(target)) {
            throw new ConflictException(
                    "Work order " + id + " cannot move from " + current
                    + " to " + target + ".");
        }
        workOrder.setStatus(target);
        if (target == WorkOrderStatus.COMPLETED) {
            workOrder.setCompletedAt(Instant.now());
        }
        return WorkOrderResponse.from(workOrder);
    }

    private WorkOrder requireWorkOrder(Long id) {
        return workOrderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Work order " + id + " not found."));
    }

    private Property requireProperty(Long id) {
        return propertyRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Property " + id + " not found."));
    }

    private Unit requireUnit(Long id) {
        return unitRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Unit " + id + " not found."));
    }

    private Vendor requireVendor(Long id) {
        return vendorRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Vendor " + id + " not found."));
    }

    private Tenant requireTenant(Long id) {
        return tenantRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Tenant " + id + " not found."));
    }
}
