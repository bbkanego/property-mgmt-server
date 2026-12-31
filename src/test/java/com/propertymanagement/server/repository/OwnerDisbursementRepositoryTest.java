package com.propertymanagement.server.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.propertymanagement.server.domain.Owner;
import com.propertymanagement.server.domain.OwnerDisbursement;
import com.propertymanagement.server.domain.Property;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

/** Slice test for OwnerDisbursementRepository (see OwnerRepositoryTest for rationale). */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
class OwnerDisbursementRepositoryTest {

    @Autowired
    OwnerDisbursementRepository disbursementRepository;

    @Autowired
    OwnerRepository ownerRepository;

    @Autowired
    PropertyRepository propertyRepository;

    private Property maple() {
        return propertyRepository.save(new Property("Maple Court Apartments", "12 Maple Court", 1, "active"));
    }

    private Owner dana() {
        return ownerRepository.save(new Owner("Dana Whitfield", "dana@example.com", "555-0301"));
    }

    @Test
    void findByOwnerIdOrdersPayoutHistoryNewestFirst() {
        Property maple = maple();
        Owner dana = dana();

        disbursementRepository.save(new OwnerDisbursement(dana, maple,
                new BigDecimal("1200.00"), LocalDate.of(2024, 1, 10)));
        disbursementRepository.save(new OwnerDisbursement(dana, maple,
                new BigDecimal("1500.00"), LocalDate.of(2024, 3, 1)));
        disbursementRepository.save(new OwnerDisbursement(dana, maple,
                new BigDecimal("1000.00"), LocalDate.of(2024, 2, 1)));

        assertThat(disbursementRepository.findByOwnerIdOrderByPaidOnDesc(dana.getId()))
                .extracting(OwnerDisbursement::getPaidOn)
                .containsExactly(
                        LocalDate.of(2024, 3, 1),
                        LocalDate.of(2024, 2, 1),
                        LocalDate.of(2024, 1, 10));
    }

    @Test
    void findByPropertyIdReturnsPayoutsFromOneProperty() {
        Property maple = maple();
        Property cedar = propertyRepository.save(new Property("Cedar Heights", "7 Cedar Avenue", 1, "active"));
        Owner dana = dana();

        disbursementRepository.save(new OwnerDisbursement(dana, maple, new BigDecimal("1200.00"),
                LocalDate.of(2024, 1, 10)));
        disbursementRepository.save(new OwnerDisbursement(dana, maple, new BigDecimal("1500.00"),
                LocalDate.of(2024, 3, 1)));
        disbursementRepository.save(new OwnerDisbursement(dana, cedar, new BigDecimal("900.00"),
                LocalDate.of(2024, 2, 15)));

        assertThat(disbursementRepository.findByPropertyIdOrderByPaidOnDesc(maple.getId())).hasSize(2);
        assertThat(disbursementRepository.findByPropertyIdOrderByPaidOnDesc(cedar.getId())).hasSize(1);
    }

    @Test
    void findByPaidOnBetweenIsInclusiveOnBothBounds() {
        Property maple = maple();
        Owner dana = dana();

        disbursementRepository.save(new OwnerDisbursement(dana, maple, new BigDecimal("100.00"),
                LocalDate.of(2023, 12, 31)));
        disbursementRepository.save(new OwnerDisbursement(dana, maple, new BigDecimal("100.00"),
                LocalDate.of(2024, 1, 1)));
        disbursementRepository.save(new OwnerDisbursement(dana, maple, new BigDecimal("100.00"),
                LocalDate.of(2024, 6, 30)));
        disbursementRepository.save(new OwnerDisbursement(dana, maple, new BigDecimal("100.00"),
                LocalDate.of(2024, 7, 1)));

        assertThat(disbursementRepository.findByPaidOnBetween(
                LocalDate.of(2024, 1, 1), LocalDate.of(2024, 6, 30))).hasSize(2);
    }

    @Test
    void periodAndReferenceRoundTripAndShortConstructorDefaultsToNull() {
        Property maple = maple();
        Owner dana = dana();

        // Full period payout with a bank reference.
        OwnerDisbursement full = disbursementRepository.save(new OwnerDisbursement(dana, maple,
                new BigDecimal("2700.00"), LocalDate.of(2024, 1, 1), LocalDate.of(2024, 3, 31),
                LocalDate.of(2024, 4, 5), "chk-7781"));
        // First payout without a formal period or reference.
        OwnerDisbursement first = disbursementRepository.save(new OwnerDisbursement(dana, maple,
                new BigDecimal("900.00"), LocalDate.of(2024, 1, 10)));

        OwnerDisbursement reloaded = disbursementRepository.findById(full.getId()).orElseThrow();
        assertThat(reloaded.getPeriodStart()).isEqualTo(LocalDate.of(2024, 1, 1));
        assertThat(reloaded.getPeriodEnd()).isEqualTo(LocalDate.of(2024, 3, 31));
        assertThat(reloaded.getReference()).isEqualTo("chk-7781");

        OwnerDisbursement reloadedFirst = disbursementRepository.findById(first.getId()).orElseThrow();
        assertThat(reloadedFirst.getPeriodStart()).isNull();
        assertThat(reloadedFirst.getPeriodEnd()).isNull();
        assertThat(reloadedFirst.getReference()).isNull();
    }

    @Test
    void reversedPeriodIsRejected() {
        Property maple = maple();
        Owner dana = dana();

        assertThatThrownBy(() -> new OwnerDisbursement(dana, maple,
                new BigDecimal("2700.00"), LocalDate.of(2024, 4, 1), LocalDate.of(2024, 1, 1),
                LocalDate.of(2024, 4, 5), "chk-7781"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
