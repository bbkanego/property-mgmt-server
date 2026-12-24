package com.propertymanagement.server.service;

import com.propertymanagement.server.domain.Expense;
import com.propertymanagement.server.domain.Vendor;
import com.propertymanagement.server.domain.WorkOrder;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.repository.ExpenseRepository;
import com.propertymanagement.server.repository.VendorRepository;
import com.propertymanagement.server.repository.WorkOrderRepository;
import com.propertymanagement.server.web.dto.CreateExpenseRequest;
import com.propertymanagement.server.web.dto.ExpenseResponse;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Vendor payout recording. Expenses are filed against a vendor — optionally
 * against the work order they pay for (costs incurred directly, e.g. a phone
 * call about a job that was never ticketed, leave the work order NULL).
 *
 * The expense date defaults to today (like PaymentService.paidOn) and the
 * amount floor (>= 0) is enforced by the request DTO, matching the schema
 * CHECK. There is deliberately no status gate between work-order lifecycle
 * and expenses — payouts are recorded as money actually left the building,
 * whenever that happened relative to the job's status.
 *
 * Expense → ledger integration is out of scope: nothing in this codebase
 * writes ledger_entries today (payments included), so expenses stay
 * ledger-free for now, consistent with payments.
 */
@Service
@Transactional(readOnly = true)
public class ExpenseService {

    private final ExpenseRepository expenseRepository;
    private final VendorRepository vendorRepository;
    private final WorkOrderRepository workOrderRepository;

    public ExpenseService(ExpenseRepository expenseRepository,
                          VendorRepository vendorRepository,
                          WorkOrderRepository workOrderRepository) {
        this.expenseRepository = expenseRepository;
        this.vendorRepository = vendorRepository;
        this.workOrderRepository = workOrderRepository;
    }

    /**
     * All expenses, or one work order's payout history via ?workOrderId=, or
     * one vendor's spend via ?vendorId= (workOrderId wins when both are
     * given — the chargeId-over-leaseId rule from payments), newest expense
     * date first.
     */
    @Transactional(readOnly = true)
    public List<ExpenseResponse> findAll(Long workOrderId, Long vendorId) {
        List<Expense> expenses;
        if (workOrderId != null) {
            expenses = expenseRepository.findByWorkOrderId(workOrderId);
        } else if (vendorId != null) {
            expenses = expenseRepository.findByVendorIdOrderByExpenseDateDesc(vendorId);
        } else {
            expenses = expenseRepository.findAll();
        }
        return expenses.stream()
                .sorted(Comparator.comparing(Expense::getExpenseDate).reversed()
                        .thenComparing(Comparator.comparing(Expense::getId).reversed()))
                .map(ExpenseResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ExpenseResponse find(Long id) {
        return ExpenseResponse.from(requireExpense(id));
    }

    /**
     * Records money paid out to a vendor. The vendor is required; the work
     * order is optional. expenseDate defaults to today; invoiceNumber is the
     * vendor receipt number when available.
     */
    @Transactional
    public ExpenseResponse create(CreateExpenseRequest request) {
        Vendor vendor = requireVendor(request.vendorId());
        WorkOrder workOrder = request.workOrderId() == null
                ? null
                : requireWorkOrder(request.workOrderId());
        LocalDate expenseDate = request.expenseDate() == null
                ? LocalDate.now()
                : request.expenseDate();
        Expense expense = new Expense(vendor, workOrder, request.description(),
                request.amount(), expenseDate, request.invoiceNumber());
        return ExpenseResponse.from(expenseRepository.save(expense));
    }

    private Expense requireExpense(Long id) {
        return expenseRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Expense " + id + " not found."));
    }

    private Vendor requireVendor(Long id) {
        return vendorRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Vendor " + id + " not found."));
    }

    private WorkOrder requireWorkOrder(Long id) {
        return workOrderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Work order " + id + " not found."));
    }
}
