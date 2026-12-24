package com.propertymanagement.server.repository;

import com.propertymanagement.server.domain.Charge;
import com.propertymanagement.server.domain.ChargeStatus;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for the charges table. */
public interface ChargeRepository extends JpaRepository<Charge, Long> {

    /** Charges owed under one lease contract, oldest due date first. */
    List<Charge> findByLeaseIdOrderByDueDateAsc(Long leaseId);

    /** Charges under one lease in a given state (open balance, paid ledger). */
    List<Charge> findByLeaseIdAndStatus(Long leaseId, ChargeStatus status);

    /** Charges in a given state due before the given date — the overdue scan
     * pairs ChargeStatus.OPEN with "today" (see Charge.isOverdue). */
    List<Charge> findByStatusAndDueDateBefore(ChargeStatus status, LocalDate dueBefore);
}
