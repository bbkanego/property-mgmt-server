package com.propertymanagement.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.propertymanagement.server.domain.Expense;
import com.propertymanagement.server.domain.Property;
import com.propertymanagement.server.domain.Vendor;
import com.propertymanagement.server.domain.WorkOrder;
import com.propertymanagement.server.domain.WorkOrderPriority;
import com.propertymanagement.server.domain.WorkOrderStatus;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.repository.ExpenseRepository;
import com.propertymanagement.server.repository.VendorRepository;
import com.propertymanagement.server.repository.WorkOrderRepository;
import com.propertymanagement.server.web.dto.CreateExpenseRequest;
import com.propertymanagement.server.web.dto.ExpenseResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Payout recording semantics: the vendor is required and the work order is
 * optional (direct costs stay un-ticketed), expenseDate defaults to today,
 * and the work-order lifecycle deliberately does NOT gate expenses — money
 * that left the building is recorded whenever it happened relative to the
 * job. Lists answer newest expense date first, and workOrderId wins over
 * vendorId when both filters are given.
 */
@ExtendWith(MockitoExtension.class)
class ExpenseServiceTest {

    @Mock
    ExpenseRepository expenseRepository;

    @Mock
    VendorRepository vendorRepository;

    @Mock
    WorkOrderRepository workOrderRepository;

    private ExpenseService service() {
        return new ExpenseService(expenseRepository, vendorRepository, workOrderRepository);
    }

    private Vendor ace() {
        return EntityIds.withId(new Vendor("Ace Plumbing", "ace@example.com", "555-0200"), 1L);
    }

    private WorkOrder job(long id, WorkOrderStatus status) {
        Property property = EntityIds.withId(
                new Property("Maple Court Apartments", "12 Maple Court", 24, "active"), 10L);
        return EntityIds.withId(new WorkOrder(property, "Leaky faucet",
                "Kitchen faucet drips.", WorkOrderPriority.HIGH, status), id);
    }

    private Expense expense(long id, LocalDate expenseDate) {
        return EntityIds.withId(
                new Expense(ace(), null, "Service call", new BigDecimal("120.00"),
                        expenseDate, null), id);
    }

    @Test
    void createDefaultsExpenseDateToToday() {
        Vendor vendor = ace();
        when(vendorRepository.findById(1L)).thenReturn(Optional.of(vendor));
        when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> inv.getArgument(0));

        ExpenseResponse response = service().create(new CreateExpenseRequest(
                1L, null, "Phone call about the faucet", new BigDecimal("35.00"), null, null));

        ArgumentCaptor<Expense> saved = ArgumentCaptor.forClass(Expense.class);
        verify(expenseRepository).save(saved.capture());
        assertThat(saved.getValue().getExpenseDate()).isEqualTo(LocalDate.now());
        assertThat(saved.getValue().getWorkOrder()).isNull(); // direct cost
        assertThat(response.vendorName()).isEqualTo("Ace Plumbing");
        assertThat(response.workOrderId()).isNull();
        assertThat(response.amount()).isEqualByComparingTo(new BigDecimal("35.00"));
    }

    @Test
    void createKeepsGivenExpenseDateAndInvoice() {
        Vendor vendor = ace();
        WorkOrder workOrder = job(2L, WorkOrderStatus.COMPLETED);
        when(vendorRepository.findById(1L)).thenReturn(Optional.of(vendor));
        when(workOrderRepository.findById(2L)).thenReturn(Optional.of(workOrder));
        when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> inv.getArgument(0));

        ExpenseResponse response = service().create(new CreateExpenseRequest(
                1L, 2L, "Faucet repair", new BigDecimal("180.00"),
                LocalDate.of(2026, 12, 15), "INV-7788"));

        ArgumentCaptor<Expense> saved = ArgumentCaptor.forClass(Expense.class);
        verify(expenseRepository).save(saved.capture());
        assertThat(saved.getValue().getExpenseDate()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(saved.getValue().getInvoiceNumber()).isEqualTo("INV-7788");
        assertThat(response.expenseDate()).isEqualTo(LocalDate.of(2026, 12, 15));
    }

    @Test
    void completedJobDoesNotGateExpense() {
        Vendor vendor = ace();
        WorkOrder workOrder = job(2L, WorkOrderStatus.COMPLETED);
        when(vendorRepository.findById(1L)).thenReturn(Optional.of(vendor));
        when(workOrderRepository.findById(2L)).thenReturn(Optional.of(workOrder));
        when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> inv.getArgument(0));

        ExpenseResponse response = service().create(new CreateExpenseRequest(
                1L, 2L, "Parts", new BigDecimal("60.00"), null, null));

        assertThat(response.workOrderId()).isEqualTo(2L); // no status check anywhere
    }

    @Test
    void createWithUnknownVendorIsNotFound() {
        when(vendorRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().create(new CreateExpenseRequest(
                99L, null, "Phone call", new BigDecimal("35.00"), null, null)))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Vendor 99 not found");
        verifyNoInteractions(expenseRepository);
    }

    @Test
    void createWithUnknownWorkOrderIsNotFound() {
        Vendor vendor = ace();
        when(vendorRepository.findById(1L)).thenReturn(Optional.of(vendor));
        when(workOrderRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().create(new CreateExpenseRequest(
                1L, 99L, "Faucet repair", new BigDecimal("180.00"), null, null)))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Work order 99 not found");
        verifyNoInteractions(expenseRepository);
    }

    @Test
    void findAllAnswersNewestExpenseDateFirst() {
        Expense older = expense(1L, LocalDate.of(2026, 12, 1));
        Expense newer = expense(2L, LocalDate.of(2026, 12, 15));
        // Repository answer arrives oldest-first — the service pins the order.
        when(expenseRepository.findAll()).thenReturn(List.of(older, newer));

        List<ExpenseResponse> responses = service().findAll(null, null);

        assertThat(responses).extracting(ExpenseResponse::id).containsExactly(2L, 1L);
    }

    @Test
    void findAllBreaksDateTiesWithIdDescending() {
        Expense first = expense(1L, LocalDate.of(2026, 12, 15));
        Expense second = expense(2L, LocalDate.of(2026, 12, 15));
        when(expenseRepository.findAll()).thenReturn(List.of(first, second));

        List<ExpenseResponse> responses = service().findAll(null, null);

        assertThat(responses).extracting(ExpenseResponse::id).containsExactly(2L, 1L);
    }

    @Test
    void findAllWithWorkOrderIdWinsOverVendorId() {
        Expense expense = expense(1L, LocalDate.of(2026, 12, 15));
        when(expenseRepository.findByWorkOrderId(2L)).thenReturn(List.of(expense));

        List<ExpenseResponse> responses = service().findAll(2L, 1L);

        assertThat(responses).hasSize(1);
        verify(expenseRepository, never()).findByVendorIdOrderByExpenseDateDesc(1L);
        verifyNoInteractions(vendorRepository);
    }

    @Test
    void findAllWithVendorIdOnly() {
        Expense expense = expense(1L, LocalDate.of(2026, 12, 15));
        when(expenseRepository.findByVendorIdOrderByExpenseDateDesc(1L)).thenReturn(List.of(expense));

        List<ExpenseResponse> responses = service().findAll(null, 1L);

        assertThat(responses).hasSize(1);
        verify(expenseRepository, never()).findAll();
    }

    @Test
    void findUnknownExpenseIsNotFound() {
        when(expenseRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().find(99L))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Expense 99 not found");
    }
}
