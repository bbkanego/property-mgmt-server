package com.propertymanagement.server.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.propertymanagement.server.domain.Charge;
import com.propertymanagement.server.domain.Lease;
import com.propertymanagement.server.domain.Payment;
import com.propertymanagement.server.domain.PaymentMethod;
import com.propertymanagement.server.domain.Property;
import com.propertymanagement.server.domain.Unit;
import com.propertymanagement.server.domain.UnitStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

/** Slice test for PaymentRepository (see OwnerRepositoryTest for rationale). */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
class PaymentRepositoryTest {

    @Autowired
    PaymentRepository paymentRepository;

    @Autowired
    LeaseRepository leaseRepository;

    @Autowired
    ChargeRepository chargeRepository;

    @Autowired
    UnitRepository unitRepository;

    @Autowired
    PropertyRepository propertyRepository;

    private Lease lease() {
        Property maple = propertyRepository.save(new Property("Maple Court Apartments", "12 Maple Court", 1, "active"));
        Unit u = unitRepository.save(new Unit(maple, "101", 2, new BigDecimal("1.0"),
                new BigDecimal("1500.00"), UnitStatus.OCCUPIED));
        return leaseRepository.save(new Lease(u, LocalDate.of(2024, 1, 1), null, new BigDecimal("1500.00")));
    }

    @Test
    void findByLeaseIdOrdersPaymentsNewestFirst() {
        Lease l = lease();
        paymentRepository.save(new Payment(l, null, new BigDecimal("1500.00"), LocalDate.of(2024, 1, 15),
                PaymentMethod.CASH, null));
        paymentRepository.save(new Payment(l, null, new BigDecimal("1500.00"), LocalDate.of(2024, 3, 1),
                PaymentMethod.BANK_TRANSFER, "tr-42"));
        paymentRepository.save(new Payment(l, null, new BigDecimal("1500.00"), LocalDate.of(2024, 2, 1),
                PaymentMethod.CARD, null));

        assertThat(paymentRepository.findByLeaseIdOrderByPaidOnDesc(l.getId()))
                .extracting(Payment::getPaidOn)
                .containsExactly(
                        LocalDate.of(2024, 3, 1),
                        LocalDate.of(2024, 2, 1),
                        LocalDate.of(2024, 1, 15));
    }

    @Test
    void findByCharges_IdReturnsEveryPaymentSettlingThatCharge() {
        Lease l = lease();
        Charge rent = chargeRepository.save(
                new Charge(l, "January rent", new BigDecimal("1500.00"), LocalDate.of(2024, 1, 1)));
        Charge fee = chargeRepository.save(
                new Charge(l, "Late fee", new BigDecimal("75.00"), LocalDate.of(2024, 2, 1)));

        // One payment settling rent only.
        paymentRepository.save(new Payment(l, Set.of(rent), new BigDecimal("1500.00"), LocalDate.of(2024, 1, 20),
                PaymentMethod.CASH, null));
        // One payment settling both charges — a single check covering rent + fee.
        paymentRepository.save(new Payment(l, Set.of(rent, fee), new BigDecimal("1575.00"), LocalDate.of(2024, 2, 10),
                PaymentMethod.CARD, null));
        // Stand-alone advance payment, tied to no charge at all.
        paymentRepository.save(new Payment(l, Set.of(), new BigDecimal("500.00"), LocalDate.of(2024, 3, 1),
                PaymentMethod.ONLINE, null));

        assertThat(paymentRepository.findByCharges_Id(rent.getId())).hasSize(2);
        assertThat(paymentRepository.findByCharges_Id(fee.getId())).hasSize(1);
        assertThat(paymentRepository.findByCharges_Id(999999L)).isEmpty();
    }

    @Test
    void findByPaidOnBetweenIsInclusiveOnBothBounds() {
        Lease l = lease();
        paymentRepository.save(new Payment(l, null, new BigDecimal("100.00"), LocalDate.of(2023, 12, 31),
                PaymentMethod.CASH, null));
        paymentRepository.save(new Payment(l, null, new BigDecimal("100.00"), LocalDate.of(2024, 1, 1),
                PaymentMethod.CASH, null));
        paymentRepository.save(new Payment(l, null, new BigDecimal("100.00"), LocalDate.of(2024, 6, 30),
                PaymentMethod.CASH, null));
        paymentRepository.save(new Payment(l, null, new BigDecimal("100.00"), LocalDate.of(2024, 7, 1),
                PaymentMethod.CASH, null));

        assertThat(paymentRepository.findByPaidOnBetween(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 6, 30)))
                .hasSize(2);
    }
}
