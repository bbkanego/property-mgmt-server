package com.propertymanagement.server.repository;

import com.propertymanagement.server.domain.Lease;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Data access for the leases table. Leases are kept as history rows via the
 * start/end date paradigm (see Lease.isActive()): endDate IS NULL means the
 * lease is still active.
 */
public interface LeaseRepository extends JpaRepository<Lease, Long> {

    /** A unit's lease history, newest first. */
    List<Lease> findByUnitIdOrderByStartDateDesc(Long unitId);

    /** The unit's current contract (endDate IS NULL); normally at most one. */
    Optional<Lease> findByUnitIdAndEndDateIsNull(Long unitId);

    /** Every lease (past and present) a tenant appears on, via lease_tenants. */
    List<Lease> findByTenants_Id(Long tenantId);

    /**
     * Leases overlapping [from, to] on one unit (both bounds inclusive; a
     * NULL endDate runs open-ended). Used by the service layer to enforce
     * "one active lease per unit" when dating new or renewed contracts.
     */
    @Query("""
            select l from Lease l
            where l.unit.id = :unitId
              and l.startDate <= :to
              and (l.endDate is null or l.endDate >= :from)
            """)
    List<Lease> findOverlapping(@Param("unitId") Long unitId,
                                @Param("from") LocalDate from,
                                @Param("to") LocalDate to);
}
