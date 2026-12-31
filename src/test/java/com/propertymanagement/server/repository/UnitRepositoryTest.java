package com.propertymanagement.server.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.propertymanagement.server.domain.Property;
import com.propertymanagement.server.domain.Unit;
import com.propertymanagement.server.domain.UnitStatus;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

/** Slice test for UnitRepository (see OwnerRepositoryTest for rationale). */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
class UnitRepositoryTest {

    @Autowired
    UnitRepository unitRepository;

    @Autowired
    PropertyRepository propertyRepository;

    private Property maple() {
        return propertyRepository.save(new Property("Maple Court Apartments", "12 Maple Court", 3, "active"));
    }

    private Property cedar() {
        return propertyRepository.save(new Property("Cedar Heights", "7 Cedar Avenue", 1, "active"));
    }

    private Unit unit(Property property, String number, UnitStatus status) {
        return unitRepository.save(new Unit(property, number, 2, new BigDecimal("1.0"),
                new BigDecimal("1500.00"), status));
    }

    @Test
    void findByPropertyIdAndUnitNumberScopesToTheProperty() {
        Property maple = maple();
        Property cedar = cedar();
        unit(maple, "101", UnitStatus.VACANT);
        unit(maple, "102", UnitStatus.OCCUPIED);
        unit(cedar, "101", UnitStatus.VACANT);

        assertThat(unitRepository.findByPropertyIdAndUnitNumber(maple.getId(), "102")).isPresent();
        assertThat(unitRepository.findByPropertyIdAndUnitNumber(maple.getId(), "999")).isEmpty();
        // Cedar's "101" is a different unit row — the lookup is per property.
        assertThat(unitRepository.findByPropertyIdAndUnitNumber(cedar.getId(), "101")).isPresent();
        assertThat(unitRepository.findByPropertyIdAndUnitNumber(cedar.getId(), "102")).isEmpty();
    }

    @Test
    void findByPropertyIdOrdersByUnitNumber() {
        Property maple = maple();
        unit(maple, "102", UnitStatus.VACANT);
        unit(maple, "101", UnitStatus.OCCUPIED);
        unit(maple, "103", UnitStatus.MAINTENANCE);

        assertThat(unitRepository.findByPropertyIdOrderByUnitNumberAsc(maple.getId()))
                .extracting(Unit::getUnitNumber)
                .containsExactly("101", "102", "103");
    }

    @Test
    void findByStatusFindsUnitsInAnOccupancyState() {
        Property maple = maple();
        unit(maple, "101", UnitStatus.VACANT);
        unit(maple, "102", UnitStatus.VACANT);
        unit(maple, "103", UnitStatus.MAINTENANCE);

        assertThat(unitRepository.findByStatus(UnitStatus.VACANT)).hasSize(2);
        assertThat(unitRepository.findByStatus(UnitStatus.MAINTENANCE)).hasSize(1);
        assertThat(unitRepository.findByStatus(UnitStatus.OCCUPIED)).isEmpty();
    }

    @Test
    void existsByPropertyIdAndUnitNumberReflectsOccupiedNumbers() {
        Property maple = maple();
        Property cedar = cedar();
        unit(maple, "101", UnitStatus.VACANT);

        assertThat(unitRepository.existsByPropertyIdAndUnitNumber(maple.getId(), "101")).isTrue();
        assertThat(unitRepository.existsByPropertyIdAndUnitNumber(maple.getId(), "404")).isFalse();
        assertThat(unitRepository.existsByPropertyIdAndUnitNumber(cedar.getId(), "101")).isFalse();
    }
}
