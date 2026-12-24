package com.propertymanagement.server.repository;

import com.propertymanagement.server.domain.LedgerDirection;
import com.propertymanagement.server.domain.LedgerEntry;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for the ledger_entries table. */
public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    /** One property's ledger, newest posting first. */
    List<LedgerEntry> findByPropertyIdOrderByPostedOnDesc(Long propertyId);

    /** One direction of a property's ledger (receipts vs. payouts). */
    List<LedgerEntry> findByPropertyIdAndDirectionOrderByPostedOnDesc(
            Long propertyId, LedgerDirection direction);

    /** Entries posted within a reporting window (inclusive). */
    List<LedgerEntry> findByPostedOnBetween(LocalDate from, LocalDate to);
}
