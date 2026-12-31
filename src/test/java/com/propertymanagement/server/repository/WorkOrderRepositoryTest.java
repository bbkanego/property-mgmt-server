package com.propertymanagement.server.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.propertymanagement.server.domain.Property;
import com.propertymanagement.server.domain.Tenant;
import com.propertymanagement.server.domain.Unit;
import com.propertymanagement.server.domain.UnitStatus;
import com.propertymanagement.server.domain.Vendor;
import com.propertymanagement.server.domain.WorkOrder;
import com.propertymanagement.server.domain.WorkOrderPriority;
import com.propertymanagement.server.domain.WorkOrderStatus;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

/**
 * Slice test for WorkOrderRepository — including the NULL-unit (common-area)
 * and NULL-vendor (unassigned) finder semantics. See OwnerRepositoryTest
 * for the slice-test rationale.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
class WorkOrderRepositoryTest {

    @Autowired
    WorkOrderRepository workOrderRepository;

    @Autowired
    UnitRepository unitRepository;

    @Autowired
    PropertyRepository propertyRepository;

    @Autowired
    VendorRepository vendorRepository;

    @Autowired
    TenantRepository tenantRepository;

    private Property maple() {
        return propertyRepository.save(new Property("Maple Court Apartments", "12 Maple Court", 1, "active"));
    }

    private Property cedar() {
        return propertyRepository.save(new Property("Cedar Heights", "7 Cedar Avenue", 1, "active"));
    }

    private Unit unit(Property property) {
        return unitRepository.save(new Unit(property, "101", 2, new BigDecimal("1.0"),
                new BigDecimal("1500.00"), UnitStatus.OCCUPIED));
    }

    @Test
    void findByPropertyIdIncludesCommonAreaJobs() {
        Property maple = maple();
        Property cedar = cedar();
        Unit u = unit(maple);

        // Unit job, common-area job (no unit), and a job at another property.
        WorkOrder unitJob = new WorkOrder(maple, "Leaky faucet", "Kitchen sink drips.", WorkOrderPriority.HIGH);
        unitJob.setUnit(u);
        workOrderRepository.save(unitJob);
        workOrderRepository.save(new WorkOrder(maple, "Lobby paint", "Refresh common-area paint.", WorkOrderPriority.LOW));
        workOrderRepository.save(new WorkOrder(cedar, "Broken lock", "Front door lock.", WorkOrderPriority.MEDIUM));

        assertThat(workOrderRepository.findByPropertyId(maple.getId())).hasSize(2);
        assertThat(workOrderRepository.findByPropertyId(cedar.getId())).hasSize(1);
    }

    @Test
    void findByPropertyIdAndStatusFiltersLifecycleState() {
        Property maple = maple();
        workOrderRepository.save(new WorkOrder(maple, "Leaky faucet", null, WorkOrderPriority.HIGH));
        workOrderRepository.save(
                new WorkOrder(maple, "Lobby paint", null, WorkOrderPriority.LOW, WorkOrderStatus.IN_PROGRESS));

        assertThat(workOrderRepository.findByPropertyIdAndStatus(maple.getId(), WorkOrderStatus.OPEN)).hasSize(1);
        assertThat(workOrderRepository.findByPropertyIdAndStatus(maple.getId(), WorkOrderStatus.IN_PROGRESS)).hasSize(1);
        assertThat(workOrderRepository.findByPropertyIdAndStatus(maple.getId(), WorkOrderStatus.COMPLETED)).isEmpty();
    }

    @Test
    void findByUnitIdMatchesOnlyJobsTiedToThatUnit() {
        Property maple = maple();
        Unit u = unit(maple);
        WorkOrder unitJob = new WorkOrder(maple, "Leaky faucet", null, WorkOrderPriority.HIGH);
        unitJob.setUnit(u);
        workOrderRepository.save(unitJob);
        // Common-area job at the same property — unit stays NULL.
        workOrderRepository.save(new WorkOrder(maple, "Lobby paint", null, WorkOrderPriority.LOW));

        assertThat(workOrderRepository.findByUnitId(u.getId())).hasSize(1);
        assertThat(workOrderRepository.findByUnitId(999999L)).isEmpty();
    }

    @Test
    void findByVendorIdReturnsTheVendorQueue() {
        Property maple = maple();
        Vendor acme = vendorRepository.save(new Vendor("Acme Plumbing", null, null));
        WorkOrder assigned = new WorkOrder(maple, "Leaky faucet", null, WorkOrderPriority.HIGH,
                WorkOrderStatus.IN_PROGRESS);
        assigned.setVendor(acme);
        workOrderRepository.save(assigned);
        // Unassigned job — vendor stays NULL.
        workOrderRepository.save(new WorkOrder(maple, "Lobby paint", null, WorkOrderPriority.LOW));

        assertThat(workOrderRepository.findByVendorId(acme.getId())).hasSize(1);
        assertThat(workOrderRepository.findByVendorId(999999L)).isEmpty();
    }

    @Test
    void findByUnitIsNullFindsCommonAreaJobs() {
        Property maple = maple();
        Unit u = unit(maple);
        WorkOrder unitJob = new WorkOrder(maple, "Leaky faucet", null, WorkOrderPriority.HIGH);
        unitJob.setUnit(u);
        workOrderRepository.save(unitJob);
        workOrderRepository.save(new WorkOrder(maple, "Lobby paint", null, WorkOrderPriority.LOW));
        workOrderRepository.save(new WorkOrder(maple, "Hallway carpet", null, WorkOrderPriority.MEDIUM));

        assertThat(workOrderRepository.findByUnitIsNull()).hasSize(2);
    }

    @Test
    void findByReportedByIdReturnsJobsTheTenantReported() {
        Property maple = maple();
        Unit u = unit(maple);
        Tenant riley = tenantRepository.save(new Tenant("Riley Chen", "riley@example.com", "555-0201"));
        Tenant maria = tenantRepository.save(new Tenant("Maria Gomez", "maria@example.com", "555-0202"));

        // Riley reported two issues at the unit; Maria reported one elsewhere.
        WorkOrder faucet = new WorkOrder(maple, "Leaky faucet", null, WorkOrderPriority.HIGH);
        faucet.setUnit(u);
        faucet.setReportedBy(riley);
        workOrderRepository.save(faucet);
        WorkOrder doorbell = new WorkOrder(maple, "Broken doorbell", null, WorkOrderPriority.LOW);
        doorbell.setReportedBy(riley);
        workOrderRepository.save(doorbell);
        workOrderRepository.save(new WorkOrder(maple, "Hallway carpet", null, WorkOrderPriority.MEDIUM));

        // Owner-reported jobs have no reporter (NULL) and must not match.
        assertThat(workOrderRepository.findByReportedById(riley.getId())).hasSize(2);
        assertThat(workOrderRepository.findByReportedById(maria.getId())).isEmpty();
        assertThat(workOrderRepository.findByReportedById(999999L)).isEmpty();
    }

    @Test
    void findByStatusReturnsTheLifecycleQueue() {
        Property maple = maple();
        workOrderRepository.save(new WorkOrder(maple, "Leaky faucet", null, WorkOrderPriority.HIGH));
        workOrderRepository.save(new WorkOrder(maple, "Lobby paint", null, WorkOrderPriority.LOW));
        workOrderRepository.save(
                new WorkOrder(maple, "Broken lock", null, WorkOrderPriority.MEDIUM, WorkOrderStatus.CANCELLED));

        assertThat(workOrderRepository.findByStatus(WorkOrderStatus.OPEN)).hasSize(2);
        assertThat(workOrderRepository.findByStatus(WorkOrderStatus.CANCELLED)).hasSize(1);
        assertThat(workOrderRepository.findByStatus(WorkOrderStatus.COMPLETED)).isEmpty();
    }
}
