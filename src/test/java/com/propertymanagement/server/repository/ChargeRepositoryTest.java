package com.propertymanagement.server.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.propertymanagement.server.domain.Charge;
import com.propertymanagement.server.domain.ChargeFrequency;
import com.propertymanagement.server.domain.ChargeStatus;
import com.propertymanagement.server.domain.Lease;
import com.propertymanagement.server.domain.Property;
import com.propertymanagement.server.domain.Unit;
import com.propertymanagement.server.domain.UnitStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

/** Slice test for ChargeRepository (see OwnerRepositoryTest for rationale). */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
class ChargeRepositoryTest {

    @Autowired
    ChargeRepository chargeRepository;

    @Autowired
    LeaseRepository leaseRepository;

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
    void findByLeaseIdOrdersChargesByDueDate() {
        Lease l = lease();
        chargeRepository.save(new Charge(l, "February rent", new BigDecimal("1500.00"), LocalDate.of(2024, 2, 1)));
        chargeRepository.save(new Charge(l, "January rent", new BigDecimal("1500.00"), LocalDate.of(2024, 1, 1)));
        chargeRepository.save(new Charge(l, "Late fee", new BigDecimal("75.00"), LocalDate.of(2024, 3, 10)));

        assertThat(chargeRepository.findByLeaseIdOrderByDueDateAsc(l.getId()))
                .extracting(Charge::getDescription)
                .containsExactly("January rent", "February rent", "Late fee");
    }

    @Test
    void findByLeaseIdAndStatusFiltersTheLedgerState() {
        Lease l = lease();
        chargeRepository.save(new Charge(l, "January rent", new BigDecimal("1500.00"), LocalDate.of(2024, 1, 1)));
        Charge paid = chargeRepository.save(
                new Charge(l, "December rent", new BigDecimal("1500.00"), LocalDate.of(2023, 12, 1), ChargeStatus.PAID));
        chargeRepository.save(
                new Charge(l, "Waived pet fee", new BigDecimal("200.00"), LocalDate.of(2024, 1, 15), ChargeStatus.VOID));

        assertThat(chargeRepository.findByLeaseIdAndStatus(l.getId(), ChargeStatus.OPEN)).hasSize(1);
        assertThat(chargeRepository.findByLeaseIdAndStatus(l.getId(), ChargeStatus.PAID)).containsExactly(paid);
        assertThat(chargeRepository.findByLeaseIdAndStatus(l.getId(), ChargeStatus.VOID)).hasSize(1);
    }

    @Test
    void frequencyDefaultsToOneTimeAndRoundTrips() {
        Lease l = lease();
        Charge oneOff = chargeRepository.save(
                new Charge(l, "Late fee", new BigDecimal("75.00"), LocalDate.of(2024, 2, 1)));
        Charge recurring = chargeRepository.save(new Charge(l, "Monthly rent",
                new BigDecimal("1500.00"), LocalDate.of(2024, 1, 1), ChargeStatus.OPEN, ChargeFrequency.MONTHLY));

        assertThat(chargeRepository.findById(oneOff.getId()).orElseThrow().getFrequency())
                .isEqualTo(ChargeFrequency.ONE_TIME);
        assertThat(chargeRepository.findById(recurring.getId()).orElseThrow().getFrequency())
                .isEqualTo(ChargeFrequency.MONTHLY);
    }

    @Test
    void findByStatusAndDueDateBeforeFindsOverdueCandidates() {
        Lease l = lease();
        LocalDate today = LocalDate.of(2024, 6, 1);

        chargeRepository.save(new Charge(l, "May rent", new BigDecimal("1500.00"), LocalDate.of(2024, 5, 31)));
        chargeRepository.save(new Charge(l, "June rent", new BigDecimal("1500.00"), today));
        chargeRepository.save(new Charge(l, "July rent", new BigDecimal("1500.00"), LocalDate.of(2024, 7, 1)));
        chargeRepository.save(
                new Charge(l, "January rent", new BigDecimal("1500.00"), LocalDate.of(2024, 1, 1), ChargeStatus.PAID));

        // Only OPEN charges strictly before "today" — matches Charge.isOverdue.
        assertThat(chargeRepository.findByStatusAndDueDateBefore(ChargeStatus.OPEN, today))
                .extracting(Charge::getDescription)
                .containsExactly("May rent");
    }
}
