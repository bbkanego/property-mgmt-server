package com.propertymanagement.server.service;

import com.propertymanagement.server.domain.Owner;
import com.propertymanagement.server.domain.OwnerDisbursement;
import com.propertymanagement.server.domain.Property;
import com.propertymanagement.server.exception.InvalidRequestException;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.repository.OwnerDisbursementRepository;
import com.propertymanagement.server.repository.OwnerRepository;
import com.propertymanagement.server.repository.PropertyRepository;
import com.propertymanagement.server.web.dto.CreateDisbursementRequest;
import com.propertymanagement.server.web.dto.DisbursementResponse;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owner payout recording: money that left the building for an owner, on one
 * of that owner's properties, settling one income window.
 *
 * The owner must be a co-owner of the property (property_owners membership —
 * the same rule property creation applies), paidOn defaults to today (like
 * ExpenseService.expenseDate and PaymentService.paidOn), and the amount floor
 * (>= 0) is enforced by the request DTO, matching the schema CHECK. The
 * period window is optional — a first payout may have no formal period — but
 * an end before the start is rejected.
 *
 * Like expenses and payments, disbursements are ledger-free: nothing in this
 * codebase writes ledger_entries today.
 */
@Service
@Transactional(readOnly = true)
public class DisbursementService {

    private final OwnerDisbursementRepository disbursementRepository;
    private final OwnerRepository ownerRepository;
    private final PropertyRepository propertyRepository;

    public DisbursementService(OwnerDisbursementRepository disbursementRepository,
                               OwnerRepository ownerRepository,
                               PropertyRepository propertyRepository) {
        this.disbursementRepository = disbursementRepository;
        this.ownerRepository = ownerRepository;
        this.propertyRepository = propertyRepository;
    }

    /**
     * All disbursements, or one owner's payout history via ?ownerId=, or one
     * property's payout history via ?propertyId= (ownerId wins when both are
     * given — the vendorId-over-propertyId-style rule from expenses), newest
     * paid-on date first.
     */
    @Transactional(readOnly = true)
    public List<DisbursementResponse> findAll(Long ownerId, Long propertyId) {
        List<OwnerDisbursement> disbursements;
        if (ownerId != null) {
            disbursements = disbursementRepository.findByOwnerIdOrderByPaidOnDesc(ownerId);
        } else if (propertyId != null) {
            disbursements = disbursementRepository.findByPropertyIdOrderByPaidOnDesc(propertyId);
        } else {
            disbursements = disbursementRepository.findAll();
        }
        return disbursements.stream()
                .sorted(Comparator.comparing(OwnerDisbursement::getPaidOn).reversed()
                        .thenComparing(Comparator.comparing(OwnerDisbursement::getId).reversed()))
                .map(DisbursementResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public DisbursementResponse find(Long id) {
        return DisbursementResponse.from(requireDisbursement(id));
    }

    /**
     * Records a payout to an owner. Both owner and property are required and
     * the owner must co-own the property; periodStart/periodEnd delimit the
     * income window (both optional), paidOn defaults to today, and reference
     * is the bank/check reference when available.
     */
    @Transactional
    public DisbursementResponse create(CreateDisbursementRequest request) {
        Owner owner = requireOwner(request.ownerId());
        Property property = requireProperty(request.propertyId());
        if (property.getOwners().stream().noneMatch(o -> o.getId().equals(owner.getId()))) {
            throw new InvalidRequestException(
                    "Owner " + request.ownerId() + " does not own property " + request.propertyId() + ".");
        }
        if (request.periodStart() != null && request.periodEnd() != null
                && request.periodEnd().isBefore(request.periodStart())) {
            throw new InvalidRequestException(
                    "periodEnd (" + request.periodEnd() + ") precedes periodStart ("
                    + request.periodStart() + ").");
        }
        LocalDate paidOn = request.paidOn() == null ? LocalDate.now() : request.paidOn();
        OwnerDisbursement disbursement = new OwnerDisbursement(owner, property, request.amount(),
                request.periodStart(), request.periodEnd(), paidOn, request.reference());
        return DisbursementResponse.from(disbursementRepository.save(disbursement));
    }

    private OwnerDisbursement requireDisbursement(Long id) {
        return disbursementRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Disbursement " + id + " not found."));
    }

    private Owner requireOwner(Long id) {
        return ownerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Owner " + id + " not found."));
    }

    private Property requireProperty(Long id) {
        return propertyRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Property " + id + " not found."));
    }
}
