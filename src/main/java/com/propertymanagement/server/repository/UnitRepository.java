package com.propertymanagement.server.repository;

import com.propertymanagement.server.domain.Unit;
import com.propertymanagement.server.domain.UnitStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for the units table. */
public interface UnitRepository extends JpaRepository<Unit, Long> {

    /** Uniqueness of (property_id, unit_number) is enforced by the schema. */
    Optional<Unit> findByPropertyIdAndUnitNumber(Long propertyId, String unitNumber);

    /** Units of one property, ordered for display. */
    List<Unit> findByPropertyIdOrderByUnitNumberAsc(Long propertyId);

    /** Units in a given occupancy state (vacancy report, maintenance queue). */
    List<Unit> findByStatus(UnitStatus status);

    /** True when a unit number is already taken in this property. */
    boolean existsByPropertyIdAndUnitNumber(Long propertyId, String unitNumber);

    /**
     * How many units a property holds — the source of truth for the
     * denormalized properties.units column (see UnitService.syncUnitCount).
     */
    long countByPropertyId(Long propertyId);
}
