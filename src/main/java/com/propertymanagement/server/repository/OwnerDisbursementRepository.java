package com.propertymanagement.server.repository;

import com.propertymanagement.server.domain.OwnerDisbursement;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for the owner_disbursements table. */
public interface OwnerDisbursementRepository extends JpaRepository<OwnerDisbursement, Long> {

    /** An owner's payout history, newest first. */
    List<OwnerDisbursement> findByOwnerIdOrderByPaidOnDesc(Long ownerId);

    /** Payouts made from one property, newest first. */
    List<OwnerDisbursement> findByPropertyIdOrderByPaidOnDesc(Long propertyId);

    /** Payouts paid within a reporting window (inclusive). */
    List<OwnerDisbursement> findByPaidOnBetween(LocalDate from, LocalDate to);
}
