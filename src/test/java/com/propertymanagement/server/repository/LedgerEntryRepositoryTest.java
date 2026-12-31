package com.propertymanagement.server.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.propertymanagement.server.domain.Charge;
import com.propertymanagement.server.domain.Expense;
import com.propertymanagement.server.domain.LedgerDirection;
import com.propertymanagement.server.domain.Lease;
import com.propertymanagement.server.domain.LedgerEntry;
import com.propertymanagement.server.domain.Payment;
import com.propertymanagement.server.domain.PaymentMethod;
import com.propertymanagement.server.domain.Property;
import com.propertymanagement.server.domain.Unit;
import com.propertymanagement.server.domain.UnitStatus;
import com.propertymanagement.server.domain.Vendor;
import com.propertymanagement.server.domain.WorkOrder;
import com.propertymanagement.server.domain.WorkOrderPriority;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

/** Slice test for LedgerEntryRepository (see OwnerRepositoryTest for rationale). */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
class LedgerEntryRepositoryTest {

    @Autowired
    LedgerEntryRepository ledgerEntryRepository;

    @Autowired
    PropertyRepository propertyRepository;

    @Autowired
    UnitRepository unitRepository;

    @Autowired
    LeaseRepository leaseRepository;

    @Autowired
    ChargeRepository chargeRepository;

    @Autowired
    PaymentRepository paymentRepository;

    @Autowired
    VendorRepository vendorRepository;

    @Autowired
    WorkOrderRepository workOrderRepository;

    @Autowired
    ExpenseRepository expenseRepository;

    private Property maple() {
        return propertyRepository.save(new Property("Maple Court Apartments", "12 Maple Court", 1, "active"));
    }

    @Test
    void findByPropertyIdOrdersLedgerNewestFirst() {
        Property maple = maple();
        Property cedar = propertyRepository.save(new Property("Cedar Heights", "7 Cedar Avenue", 1, "active"));

        ledgerEntryRepository.save(new LedgerEntry(maple, LedgerDirection.MONEY_IN,
                new BigDecimal("1500.00"), LocalDate.of(2024, 1, 20), "January rent"));
        ledgerEntryRepository.save(new LedgerEntry(maple, LedgerDirection.MONEY_OUT,
                new BigDecimal("100.00"), LocalDate.of(2024, 2, 5), "Vendor expense"));
        ledgerEntryRepository.save(new LedgerEntry(maple, LedgerDirection.MONEY_IN,
                new BigDecimal("1500.00"), LocalDate.of(2024, 3, 1), "March rent"));
        ledgerEntryRepository.save(new LedgerEntry(cedar, LedgerDirection.MONEY_IN,
                new BigDecimal("1200.00"), LocalDate.of(2024, 2, 15), "February rent"));

        assertThat(ledgerEntryRepository.findByPropertyIdOrderByPostedOnDesc(maple.getId()))
                .extracting(LedgerEntry::getPostedOn)
                .containsExactly(
                        LocalDate.of(2024, 3, 1),
                        LocalDate.of(2024, 2, 5),
                        LocalDate.of(2024, 1, 20));
    }

    @Test
    void findByPropertyIdAndDirectionSplitsReceiptsFromPayouts() {
        Property maple = maple();
        ledgerEntryRepository.save(new LedgerEntry(maple, LedgerDirection.MONEY_IN,
                new BigDecimal("1500.00"), LocalDate.of(2024, 1, 20), "January rent"));
        ledgerEntryRepository.save(new LedgerEntry(maple, LedgerDirection.MONEY_OUT,
                new BigDecimal("100.00"), LocalDate.of(2024, 2, 5), "Vendor expense"));
        ledgerEntryRepository.save(new LedgerEntry(maple, LedgerDirection.MONEY_OUT,
                new BigDecimal("900.00"), LocalDate.of(2024, 3, 1), "Owner payout"));

        assertThat(ledgerEntryRepository.findByPropertyIdAndDirectionOrderByPostedOnDesc(
                maple.getId(), LedgerDirection.MONEY_IN)).hasSize(1);
        assertThat(ledgerEntryRepository.findByPropertyIdAndDirectionOrderByPostedOnDesc(
                maple.getId(), LedgerDirection.MONEY_OUT)).hasSize(2);
    }

    @Test
    void findByPostedOnBetweenIsInclusiveOnBothBounds() {
        Property maple = maple();
        ledgerEntryRepository.save(new LedgerEntry(maple, LedgerDirection.MONEY_IN,
                new BigDecimal("100.00"), LocalDate.of(2023, 12, 31), "Before window"));
        ledgerEntryRepository.save(new LedgerEntry(maple, LedgerDirection.MONEY_IN,
                new BigDecimal("100.00"), LocalDate.of(2024, 1, 1), "First day"));
        ledgerEntryRepository.save(new LedgerEntry(maple, LedgerDirection.MONEY_OUT,
                new BigDecimal("100.00"), LocalDate.of(2024, 6, 30), "Last day"));
        ledgerEntryRepository.save(new LedgerEntry(maple, LedgerDirection.MONEY_IN,
                new BigDecimal("100.00"), LocalDate.of(2024, 7, 1), "After window"));

        assertThat(ledgerEntryRepository.findByPostedOnBetween(
                LocalDate.of(2024, 1, 1), LocalDate.of(2024, 6, 30))).hasSize(2);
    }

    @Test
    void paymentAndExpenseSourceLinksRoundTrip() {
        Property maple = maple();
        Unit u = unitRepository.save(new Unit(maple, "101", 2, new BigDecimal("1.0"),
                new BigDecimal("1500.00"), UnitStatus.OCCUPIED));
        Lease lease = leaseRepository.save(
                new Lease(u, LocalDate.of(2024, 1, 1), null, new BigDecimal("1500.00")));
        Charge rent = chargeRepository.save(new Charge(lease, "January rent",
                new BigDecimal("1500.00"), LocalDate.of(2024, 1, 1)));
        Payment payment = paymentRepository.save(new Payment(lease, Set.of(rent),
                new BigDecimal("1500.00"), LocalDate.of(2024, 1, 20), PaymentMethod.CASH, null));

        Vendor acme = vendorRepository.save(new Vendor("Acme Plumbing", null, null));
        WorkOrder job = workOrderRepository.save(
                new WorkOrder(maple, "Leaky faucet", null, WorkOrderPriority.HIGH));
        job.setUnit(u);
        Expense expense = expenseRepository.save(new Expense(acme, job, "Pipe repair",
                new BigDecimal("100.00"), LocalDate.of(2024, 2, 5), "INV-42"));

        LedgerEntry receipt = ledgerEntryRepository.save(new LedgerEntry(maple, LedgerDirection.MONEY_IN,
                new BigDecimal("1500.00"), LocalDate.of(2024, 1, 20), "January rent"));
        receipt.setPayment(payment);
        ledgerEntryRepository.save(receipt);

        LedgerEntry payout = ledgerEntryRepository.save(new LedgerEntry(maple, LedgerDirection.MONEY_OUT,
                new BigDecimal("100.00"), LocalDate.of(2024, 2, 5), "Pipe repair"));
        payout.setExpense(expense);
        ledgerEntryRepository.save(payout);

        LedgerEntry reloadedReceipt = ledgerEntryRepository.findById(receipt.getId()).orElseThrow();
        assertThat(reloadedReceipt.getPayment().getId()).isEqualTo(payment.getId());
        assertThat(reloadedReceipt.getExpense()).isNull();

        LedgerEntry reloadedPayout = ledgerEntryRepository.findById(payout.getId()).orElseThrow();
        assertThat(reloadedPayout.getExpense().getId()).isEqualTo(expense.getId());
        assertThat(reloadedPayout.getPayment()).isNull();
    }
}
