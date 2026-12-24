package com.propertymanagement.server.service;

import com.propertymanagement.server.domain.Charge;
import com.propertymanagement.server.domain.ChargeFrequency;
import com.propertymanagement.server.domain.ChargeStatus;
import com.propertymanagement.server.domain.Lease;
import com.propertymanagement.server.exception.ConflictException;
import com.propertymanagement.server.exception.InvalidRequestException;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.repository.ChargeRepository;
import com.propertymanagement.server.repository.LeaseRepository;
import com.propertymanagement.server.web.dto.ChargeResponse;
import com.propertymanagement.server.web.dto.CreateChargeRequest;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Accounts receivable: the charges owed under lease contracts and their
 * lifecycle.
 *
 * Rules enforced here (the schema only enforces column constraints):
 *   - Charges are raised against an existing lease; a lease that has ended
 *     can still carry charges (final balances do not vanish with the
 *     contract).
 *   - ONE_TIME charges are a single row; recurring charges (MONTHLY /
 *     QUARTERLY / ANNUAL) materialize `occurrences` rows up front on their
 *     cadence — there is no background scheduler.
 *   - An OPEN charge past its due date is overdue (derived per request).
 *   - Voiding waives an OPEN charge; PAID or already-VOID charges are a
 *     conflict, never silently rewritten.
 */
@Service
@Transactional(readOnly = true)
public class ChargeService {

    private final ChargeRepository chargeRepository;
    private final LeaseRepository leaseRepository;

    public ChargeService(ChargeRepository chargeRepository,
                         LeaseRepository leaseRepository) {
        this.chargeRepository = chargeRepository;
        this.leaseRepository = leaseRepository;
    }

    /** All charges, or the ledger of one lease, oldest due date first. */
    @Transactional(readOnly = true)
    public List<ChargeResponse> findAll(Long leaseId) {
        List<Charge> charges = leaseId == null
                ? chargeRepository.findAll()
                : chargeRepository.findByLeaseIdOrderByDueDateAsc(leaseId);
        return charges.stream()
                .sorted(Comparator.comparing(Charge::getDueDate).thenComparing(Charge::getId))
                .map(ChargeResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ChargeResponse find(Long id) {
        return ChargeResponse.from(requireCharge(id));
    }

    /** OPEN charges past due as of today — the AR overdue scan. */
    @Transactional(readOnly = true)
    public List<ChargeResponse> findOverdue() {
        return chargeRepository.findByStatusAndDueDateBefore(ChargeStatus.OPEN, LocalDate.now())
                .stream()
                .sorted(Comparator.comparing(Charge::getDueDate).thenComparing(Charge::getId))
                .map(ChargeResponse::from)
                .toList();
    }

    /**
     * Raises one or more charge rows under a lease. Recurring charges
     * materialize `occurrences` rows on their cadence (MONTHLY steps one
     * month per occurrence, QUARTERLY three, ANNUAL twelve); ONE_TIME
     * charges must carry exactly one occurrence.
     */
    @Transactional
    public List<ChargeResponse> create(CreateChargeRequest request) {
        Lease lease = requireLease(request.leaseId());
        ChargeFrequency frequency = request.frequency() == null
                ? ChargeFrequency.ONE_TIME
                : request.frequency();
        int occurrences = request.occurrences() == null ? 1 : request.occurrences();
        if (frequency == ChargeFrequency.ONE_TIME && occurrences > 1) {
            throw new InvalidRequestException(
                    "occurrences must be 1 for a ONE_TIME charge; got " + occurrences + ".");
        }
        int stepMonths = switch (frequency) {
            case ONE_TIME -> 0;
            case MONTHLY -> 1;
            case QUARTERLY -> 3;
            case ANNUAL -> 12;
        };
        List<Charge> charges = new ArrayList<>();
        for (int i = 0; i < occurrences; i++) {
            charges.add(new Charge(lease, request.description(), request.amount(),
                    request.dueDate().plusMonths((long) i * stepMonths),
                    ChargeStatus.OPEN, frequency));
        }
        return chargeRepository.saveAll(charges).stream()
                .map(ChargeResponse::from)
                .toList();
    }

    /** Waives an OPEN charge; settled or already-waived charges conflict. */
    @Transactional
    public ChargeResponse voidCharge(Long id) {
        Charge charge = requireCharge(id);
        if (charge.getStatus() != ChargeStatus.OPEN) {
            throw new ConflictException(
                    "Charge " + id + " is " + charge.getStatus()
                    + "; only OPEN charges can be voided.");
        }
        charge.setStatus(ChargeStatus.VOID);
        return ChargeResponse.from(charge);
    }

    private Charge requireCharge(Long id) {
        return chargeRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Charge " + id + " not found."));
    }

    private Lease requireLease(Long id) {
        return leaseRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Lease " + id + " not found."));
    }
}
