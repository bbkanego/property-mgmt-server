package com.propertymanagement.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.propertymanagement.server.domain.Property;
import com.propertymanagement.server.domain.Tenant;
import com.propertymanagement.server.domain.Unit;
import com.propertymanagement.server.domain.UnitStatus;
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
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Maintenance lifecycle rules the schema cannot express: filed jobs are
 * always OPEN with MEDIUM as the default priority, an optional unit must
 * belong to the job's property, and the OPEN → IN_PROGRESS → COMPLETED
 * (or CANCELLED-before-completion) transitions are the only legal moves —
 * terminal states, no-ops and backward moves are conflicts.
 */
@ExtendWith(MockitoExtension.class)
class WorkOrderServiceTest {

    @Mock
    WorkOrderRepository workOrderRepository;

    @Mock
    PropertyRepository propertyRepository;

    @Mock
    UnitRepository unitRepository;

    @Mock
    VendorRepository vendorRepository;

    @Mock
    TenantRepository tenantRepository;

    private WorkOrderService service() {
        return new WorkOrderService(workOrderRepository, propertyRepository,
                unitRepository, vendorRepository, tenantRepository);
    }

    private Property maple() {
        return EntityIds.withId(
                new Property("Maple Court Apartments", "12 Maple Court", 24, "active"), 1L);
    }

    private Property oak() {
        return EntityIds.withId(
                new Property("Oak Terrace", "5 Oak Terrace", 8, "active"), 2L);
    }

    private Unit unitOn(Property property, long id) {
        return EntityIds.withId(new Unit(property, "101", 2, new BigDecimal("2.0"),
                new BigDecimal("1800.00"), UnitStatus.VACANT), id);
    }

    private Vendor ace() {
        return EntityIds.withId(new Vendor("Ace Plumbing", "ace@example.com", "555-0200"), 3L);
    }

    private Tenant ada() {
        return EntityIds.withId(new Tenant("Ada Tenant", "ada@example.com", "555-0100"), 4L);
    }

    private WorkOrder job(long id, WorkOrderStatus status) {
        return EntityIds.withId(new WorkOrder(maple(), "Leaky faucet",
                "Kitchen faucet drips into the cabinet.", WorkOrderPriority.HIGH, status), id);
    }

    @Test
    void createFilesOpenJobWithDefaults() {
        Property property = maple();
        when(propertyRepository.findById(1L)).thenReturn(Optional.of(property));
        when(workOrderRepository.save(any(WorkOrder.class))).thenAnswer(inv -> inv.getArgument(0));

        WorkOrderResponse response = service().create(new CreateWorkOrderRequest(
                1L, null, "Lobby light out", null, null, null, null));

        ArgumentCaptor<WorkOrder> saved = ArgumentCaptor.forClass(WorkOrder.class);
        verify(workOrderRepository).save(saved.capture());
        WorkOrder workOrder = saved.getValue();
        assertThat(workOrder.getStatus()).isEqualTo(WorkOrderStatus.OPEN);
        assertThat(workOrder.getPriority()).isEqualTo(WorkOrderPriority.MEDIUM);
        assertThat(workOrder.getUnit()).isNull(); // common-area job
        assertThat(workOrder.getVendor()).isNull();
        assertThat(workOrder.getReportedBy()).isNull();
        assertThat(response.status()).isEqualTo(WorkOrderStatus.OPEN);
        assertThat(response.propertyName()).isEqualTo("Maple Court Apartments");
        assertThat(response.unitNumber()).isNull();
    }

    @Test
    void createLinksUnitVendorAndReporter() {
        Property property = maple();
        Unit unit = unitOn(property, 10L);
        Vendor vendor = ace();
        Tenant tenant = ada();
        when(propertyRepository.findById(1L)).thenReturn(Optional.of(property));
        when(unitRepository.findById(10L)).thenReturn(Optional.of(unit));
        when(vendorRepository.findById(3L)).thenReturn(Optional.of(vendor));
        when(tenantRepository.findById(4L)).thenReturn(Optional.of(tenant));
        when(workOrderRepository.save(any(WorkOrder.class))).thenAnswer(inv -> inv.getArgument(0));

        WorkOrderResponse response = service().create(new CreateWorkOrderRequest(
                1L, 10L, "Leaky faucet", "Kitchen faucet drips.",
                WorkOrderPriority.HIGH, 3L, 4L));

        assertThat(response.unitId()).isEqualTo(10L);
        assertThat(response.unitNumber()).isEqualTo("101");
        assertThat(response.vendorName()).isEqualTo("Ace Plumbing");
        assertThat(response.reportedByName()).isEqualTo("Ada Tenant");
        assertThat(response.priority()).isEqualTo(WorkOrderPriority.HIGH);
    }

    @Test
    void unitFromAnotherPropertyIsConflict() {
        Property property = maple();
        Unit foreignUnit = unitOn(oak(), 10L);
        when(propertyRepository.findById(1L)).thenReturn(Optional.of(property));
        when(unitRepository.findById(10L)).thenReturn(Optional.of(foreignUnit));

        assertThatThrownBy(() -> service().create(new CreateWorkOrderRequest(
                1L, 10L, "Leaky faucet", null, null, null, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("belongs to property 2, not property 1");
        verifyNoInteractions(workOrderRepository);
    }

    @Test
    void createOnUnknownPropertyIsNotFound() {
        when(propertyRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().create(new CreateWorkOrderRequest(
                99L, null, "Lobby light out", null, null, null, null)))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Property 99 not found");
        verifyNoInteractions(workOrderRepository);
    }

    @Test
    void createOnUnknownVendorIsNotFound() {
        Property property = maple();
        when(propertyRepository.findById(1L)).thenReturn(Optional.of(property));
        when(vendorRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().create(new CreateWorkOrderRequest(
                1L, null, "Lobby light out", null, null, 99L, null)))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Vendor 99 not found");
    }

    @Test
    void createOnUnknownReporterIsNotFound() {
        Property property = maple();
        when(propertyRepository.findById(1L)).thenReturn(Optional.of(property));
        when(tenantRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().create(new CreateWorkOrderRequest(
                1L, null, "Lobby light out", null, null, null, 99L)))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Tenant 99 not found");
    }

    @Test
    void findAllWithoutFiltersReturnsOldestFirst() {
        WorkOrder newer = job(2L, WorkOrderStatus.OPEN);
        WorkOrder older = job(1L, WorkOrderStatus.OPEN);
        // Repository answer arrives out of order — the service pins the order.
        when(workOrderRepository.findAll()).thenReturn(List.of(newer, older));

        List<WorkOrderResponse> responses = service().findAll(null, null);

        assertThat(responses).extracting(WorkOrderResponse::id)
                .containsExactly(1L, 2L);
    }

    @Test
    void findAllWithBothFiltersUsesPropertyAndStatus() {
        WorkOrder open = job(1L, WorkOrderStatus.OPEN);
        when(workOrderRepository.findByPropertyIdAndStatus(1L, WorkOrderStatus.OPEN))
                .thenReturn(List.of(open));

        List<WorkOrderResponse> responses = service().findAll(1L, WorkOrderStatus.OPEN);

        assertThat(responses).hasSize(1);
        verify(workOrderRepository, never()).findByPropertyId(1L);
        verify(workOrderRepository, never()).findByStatus(WorkOrderStatus.OPEN);
        verify(workOrderRepository, never()).findAll();
    }

    @Test
    void findAllWithPropertyIdOnly() {
        WorkOrder open = job(1L, WorkOrderStatus.OPEN);
        WorkOrder done = job(2L, WorkOrderStatus.COMPLETED);
        when(workOrderRepository.findByPropertyId(1L)).thenReturn(List.of(done, open));

        List<WorkOrderResponse> responses = service().findAll(1L, null);

        assertThat(responses).extracting(WorkOrderResponse::id).containsExactly(1L, 2L);
        verify(workOrderRepository, never()).findAll();
    }

    @Test
    void findAllWithStatusOnly() {
        WorkOrder open = job(1L, WorkOrderStatus.OPEN);
        when(workOrderRepository.findByStatus(WorkOrderStatus.OPEN)).thenReturn(List.of(open));

        List<WorkOrderResponse> responses = service().findAll(null, WorkOrderStatus.OPEN);

        assertThat(responses).hasSize(1);
        verify(workOrderRepository, never()).findAll();
    }

    @Test
    void openMovesToInProgress() {
        WorkOrder workOrder = job(1L, WorkOrderStatus.OPEN);
        when(workOrderRepository.findById(1L)).thenReturn(Optional.of(workOrder));

        WorkOrderResponse response = service().updateStatus(1L,
                new UpdateWorkOrderStatusRequest("IN_PROGRESS"));

        assertThat(workOrder.getStatus()).isEqualTo(WorkOrderStatus.IN_PROGRESS);
        assertThat(response.status()).isEqualTo(WorkOrderStatus.IN_PROGRESS);
        assertThat(workOrder.getCompletedAt()).isNull(); // not completed
    }

    @Test
    void openCompletesAndStampsCompletedAt() {
        WorkOrder workOrder = job(1L, WorkOrderStatus.OPEN);
        when(workOrderRepository.findById(1L)).thenReturn(Optional.of(workOrder));

        WorkOrderResponse response = service().updateStatus(1L,
                new UpdateWorkOrderStatusRequest("COMPLETED"));

        assertThat(workOrder.getStatus()).isEqualTo(WorkOrderStatus.COMPLETED);
        assertThat(workOrder.getCompletedAt()).isNotNull();
        assertThat(response.completedAt()).isEqualTo(workOrder.getCompletedAt());
    }

    @Test
    void inProgressCanCancel() {
        WorkOrder workOrder = job(1L, WorkOrderStatus.IN_PROGRESS);
        when(workOrderRepository.findById(1L)).thenReturn(Optional.of(workOrder));

        WorkOrderResponse response = service().updateStatus(1L,
                new UpdateWorkOrderStatusRequest("CANCELLED"));

        assertThat(workOrder.getStatus()).isEqualTo(WorkOrderStatus.CANCELLED);
        assertThat(workOrder.getCompletedAt()).isNull(); // cancelled, not completed
        assertThat(response.status()).isEqualTo(WorkOrderStatus.CANCELLED);
    }

    @Test
    void terminalStatesCannotMove() {
        WorkOrder completed = job(1L, WorkOrderStatus.COMPLETED);
        completed.setCompletedAt(java.time.Instant.EPOCH);
        WorkOrder cancelled = job(2L, WorkOrderStatus.CANCELLED);
        when(workOrderRepository.findById(1L)).thenReturn(Optional.of(completed));
        when(workOrderRepository.findById(2L)).thenReturn(Optional.of(cancelled));

        assertThatThrownBy(() -> service().updateStatus(1L,
                new UpdateWorkOrderStatusRequest("CANCELLED")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("terminal");
        assertThatThrownBy(() -> service().updateStatus(2L,
                new UpdateWorkOrderStatusRequest("IN_PROGRESS")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("terminal");
        assertThat(completed.getStatus()).isEqualTo(WorkOrderStatus.COMPLETED); // untouched
        assertThat(cancelled.getStatus()).isEqualTo(WorkOrderStatus.CANCELLED); // untouched
    }

    @Test
    void noOpMoveIsConflict() {
        WorkOrder workOrder = job(1L, WorkOrderStatus.OPEN);
        when(workOrderRepository.findById(1L)).thenReturn(Optional.of(workOrder));

        assertThatThrownBy(() -> service().updateStatus(1L,
                new UpdateWorkOrderStatusRequest("OPEN")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already OPEN");
        assertThat(workOrder.getStatus()).isEqualTo(WorkOrderStatus.OPEN); // untouched
    }

    @Test
    void backwardMoveIsConflict() {
        WorkOrder workOrder = job(1L, WorkOrderStatus.IN_PROGRESS);
        when(workOrderRepository.findById(1L)).thenReturn(Optional.of(workOrder));

        assertThatThrownBy(() -> service().updateStatus(1L,
                new UpdateWorkOrderStatusRequest("OPEN")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("cannot move from IN_PROGRESS to OPEN");
        assertThat(workOrder.getStatus()).isEqualTo(WorkOrderStatus.IN_PROGRESS); // untouched
    }

    @Test
    void updateStatusOnUnknownJobIsNotFound() {
        when(workOrderRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().updateStatus(99L,
                new UpdateWorkOrderStatusRequest("IN_PROGRESS")))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Work order 99 not found");
    }
}
