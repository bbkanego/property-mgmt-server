package com.propertymanagement.server.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.propertymanagement.server.domain.Lease;
import com.propertymanagement.server.domain.Property;
import com.propertymanagement.server.domain.Tenant;
import com.propertymanagement.server.domain.Unit;
import com.propertymanagement.server.domain.UnitStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

/**
 * Slice test for LeaseRepository — the history finders, the tenant M2M
 * traversal (findByTenants_Id), and the hand-written findOverlapping JPQL.
 * See OwnerRepositoryTest for the slice-test rationale.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
class LeaseRepositoryTest {

    @Autowired
    LeaseRepository leaseRepository;

    @Autowired
    UnitRepository unitRepository;

    @Autowired
    PropertyRepository propertyRepository;

    @Autowired
    TenantRepository tenantRepository;

    private Unit unit() {
        Property maple = propertyRepository.save(new Property("Maple Court Apartments", "12 Maple Court", 1, "active"));
        return unitRepository.save(new Unit(maple, "101", 2, new BigDecimal("1.0"),
                new BigDecimal("1500.00"), UnitStatus.OCCUPIED));
    }

    @Test
    void findByUnitIdOrdersLeaseHistoryNewestFirst() {
        Unit u = unit();
        leaseRepository.save(new Lease(u, LocalDate.of(2023, 1, 1), LocalDate.of(2023, 12, 31), new BigDecimal("1400.00")));
        leaseRepository.save(new Lease(u, LocalDate.of(2024, 1, 1), null, new BigDecimal("1500.00")));
        leaseRepository.save(new Lease(u, LocalDate.of(2022, 6, 15), LocalDate.of(2022, 12, 31), new BigDecimal("1300.00")));

        assertThat(leaseRepository.findByUnitIdOrderByStartDateDesc(u.getId()))
                .extracting(Lease::getStartDate)
                .containsExactly(
                        LocalDate.of(2024, 1, 1),
                        LocalDate.of(2023, 1, 1),
                        LocalDate.of(2022, 6, 15));
    }

    @Test
    void findByUnitIdAndEndDateIsNullFindsTheActiveLease() {
        Unit u = unit();
        leaseRepository.save(new Lease(u, LocalDate.of(2023, 1, 1), LocalDate.of(2023, 12, 31), new BigDecimal("1400.00")));
        Lease active = leaseRepository.save(new Lease(u, LocalDate.of(2024, 1, 1), null, new BigDecimal("1500.00")));

        assertThat(leaseRepository.findByUnitIdAndEndDateIsNull(u.getId())).contains(active);
    }

    @Test
    void findByUnitIdAndEndDateIsNullIsEmptyForAFinishedUnit() {
        Unit u = unit();
        leaseRepository.save(new Lease(u, LocalDate.of(2023, 1, 1), LocalDate.of(2023, 12, 31), new BigDecimal("1400.00")));

        assertThat(leaseRepository.findByUnitIdAndEndDateIsNull(u.getId())).isEmpty();
    }

    @Test
    void findByTenants_IdReturnsEveryLeaseTheTenantAppearsOn() {
        Unit u = unit();
        Tenant riley = tenantRepository.save(new Tenant("Riley Chen", "riley@example.com", "555-0201"));
        Tenant maria = tenantRepository.save(new Tenant("Maria Gomez", "maria@example.com", "555-0202"));

        // Riley lived in the unit under a past contract, then renewed.
        Lease past = new Lease(u, LocalDate.of(2023, 1, 1), LocalDate.of(2023, 12, 31), new BigDecimal("1400.00"));
        past.getTenants().add(riley);
        leaseRepository.save(past);

        // The renewal shares the contract with a new roommate.
        Lease current = new Lease(u, LocalDate.of(2024, 1, 1), null, new BigDecimal("1500.00"));
        current.getTenants().add(riley);
        current.getTenants().add(maria);
        leaseRepository.save(current);

        assertThat(leaseRepository.findByTenants_Id(riley.getId())).hasSize(2);
        assertThat(leaseRepository.findByTenants_Id(maria.getId())).hasSize(1);
        assertThat(leaseRepository.findByTenants_Id(999999L)).isEmpty();
    }

    @Test
    void securityDepositRoundTripsAndDefaultsToNull() {
        Unit u = unit();
        Lease withDeposit = leaseRepository.save(
                new Lease(u, LocalDate.of(2024, 1, 1), null, new BigDecimal("1500.00"), new BigDecimal("1500.00")));
        Lease waived = leaseRepository.save(
                new Lease(u, LocalDate.of(2023, 1, 1), LocalDate.of(2023, 12, 31), new BigDecimal("1400.00")));

        assertThat(leaseRepository.findById(withDeposit.getId()).orElseThrow().getSecurityDeposit())
                .isEqualByComparingTo(new BigDecimal("1500.00"));
        assertThat(leaseRepository.findById(waived.getId()).orElseThrow().getSecurityDeposit())
                .isNull();
    }

    @Test
    void findOverlappingTreatsNullEndDateAsOpenEnded() {
        Unit u = unit();
        leaseRepository.save(new Lease(u, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 6, 30), new BigDecimal("1500.00")));
        leaseRepository.save(new Lease(u, LocalDate.of(2025, 1, 1), null, new BigDecimal("1600.00")));

        // Window straddling both contracts — both overlap.
        assertThat(leaseRepository.findOverlapping(u.getId(),
                LocalDate.of(2024, 6, 15), LocalDate.of(2025, 3, 31))).hasSize(2);

        // Window entirely before both contracts — none.
        assertThat(leaseRepository.findOverlapping(u.getId(),
                LocalDate.of(2023, 1, 1), LocalDate.of(2023, 12, 31))).isEmpty();
    }

    @Test
    void findOverlappingIsInclusiveOnBothBounds() {
        Unit u = unit();
        Lease bounded = leaseRepository.save(
                new Lease(u, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 6, 30), new BigDecimal("1500.00")));

        // A single-day window exactly on the lease's end date still overlaps.
        assertThat(leaseRepository.findOverlapping(u.getId(),
                LocalDate.of(2024, 6, 30), LocalDate.of(2024, 6, 30))).containsExactly(bounded);

        // One day past the end date — no overlap.
        assertThat(leaseRepository.findOverlapping(u.getId(),
                LocalDate.of(2024, 7, 1), LocalDate.of(2024, 7, 2))).isEmpty();
    }
}
