package com.propertymanagement.server.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.propertymanagement.server.domain.Expense;
import com.propertymanagement.server.domain.Property;
import com.propertymanagement.server.domain.Vendor;
import com.propertymanagement.server.domain.WorkOrder;
import com.propertymanagement.server.domain.WorkOrderPriority;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

/** Slice test for ExpenseRepository (see OwnerRepositoryTest for rationale). */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
class ExpenseRepositoryTest {

    @Autowired
    ExpenseRepository expenseRepository;

    @Autowired
    VendorRepository vendorRepository;

    @Autowired
    WorkOrderRepository workOrderRepository;

    @Autowired
    PropertyRepository propertyRepository;

    private WorkOrder workOrder() {
        Property maple = propertyRepository.save(new Property("Maple Court Apartments", "12 Maple Court", 1, "active"));
        return workOrderRepository.save(new WorkOrder(maple, "Leaky faucet", "Kitchen sink drips.",
                WorkOrderPriority.HIGH));
    }

    private Vendor acme() {
        return vendorRepository.save(new Vendor("Acme Plumbing", "acme@example.com", "555-0301"));
    }

    @Test
    void findByVendorIdOrdersExpensesNewestFirst() {
        Vendor acme = acme();
        expenseRepository.save(new Expense(acme, null, "Pipe fittings", new BigDecimal("120.00"),
                LocalDate.of(2024, 1, 10), "INV-1"));
        expenseRepository.save(new Expense(acme, null, "Service call", new BigDecimal("85.00"),
                LocalDate.of(2024, 3, 20), "INV-2"));
        expenseRepository.save(new Expense(acme, null, "Shut-off valve", new BigDecimal("40.00"),
                LocalDate.of(2024, 2, 15), "INV-3"));

        assertThat(expenseRepository.findByVendorIdOrderByExpenseDateDesc(acme.getId()))
                .extracting(Expense::getInvoiceNumber)
                .containsExactly("INV-2", "INV-3", "INV-1");
    }

    @Test
    void findByWorkOrderIdReturnsOnlyThatJobsPayouts() {
        Vendor acme = acme();
        WorkOrder wo = workOrder();
        expenseRepository.save(new Expense(acme, wo, "Pipe fittings", new BigDecimal("120.00"),
                LocalDate.of(2024, 1, 10), "INV-1"));
        expenseRepository.save(new Expense(acme, wo, "Labor", new BigDecimal("200.00"),
                LocalDate.of(2024, 1, 12), "INV-2"));
        // Direct cost, never ticketed as a work order.
        expenseRepository.save(new Expense(acme, null, "Phone consultation", new BigDecimal("25.00"),
                LocalDate.of(2024, 2, 1), "INV-3"));

        assertThat(expenseRepository.findByWorkOrderId(wo.getId())).hasSize(2);
        assertThat(expenseRepository.findByWorkOrderId(999999L)).isEmpty();
    }

    @Test
    void findByExpenseDateBetweenIsInclusiveOnBothBounds() {
        Vendor acme = acme();
        expenseRepository.save(new Expense(acme, null, "January cost", new BigDecimal("100.00"),
                LocalDate.of(2023, 12, 31), null));
        expenseRepository.save(new Expense(acme, null, "February cost", new BigDecimal("100.00"),
                LocalDate.of(2024, 2, 1), null));
        expenseRepository.save(new Expense(acme, null, "June cost", new BigDecimal("100.00"),
                LocalDate.of(2024, 6, 30), null));
        expenseRepository.save(new Expense(acme, null, "July cost", new BigDecimal("100.00"),
                LocalDate.of(2024, 7, 1), null));

        assertThat(expenseRepository.findByExpenseDateBetween(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 6, 30)))
                .hasSize(2);
    }
}
