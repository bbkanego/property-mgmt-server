package com.propertymanagement.server.service;

import com.propertymanagement.server.domain.Charge;
import com.propertymanagement.server.domain.Lease;
import com.propertymanagement.server.domain.Tenant;
import com.propertymanagement.server.domain.Unit;
import com.propertymanagement.server.domain.UnitStatus;
import com.propertymanagement.server.exception.ConflictException;
import com.propertymanagement.server.exception.InvalidRequestException;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.repository.ChargeRepository;
import com.propertymanagement.server.repository.LeaseRepository;
import com.propertymanagement.server.repository.TenantRepository;
import com.propertymanagement.server.repository.UnitRepository;
import com.propertymanagement.server.web.dto.CreateLeaseRequest;
import com.propertymanagement.server.web.dto.LeaseResponse;
import com.propertymanagement.server.web.dto.RenewLeaseRequest;
import com.propertymanagement.server.web.dto.TerminateLeaseRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lease lifecycle: signing, terminating and renewing contracts on a unit.
 *
 * Rules enforced here (the schema only enforces column constraints):
 *   - A unit in MAINTENANCE cannot sign a lease.
 *   - Leases may not overlap on a unit (inclusive bounds; an open-ended
 *     lease runs to the horizon).
 *   - Signing raises the Security Deposit charge when a deposit is due
 *     (0 waives it), and occupies the unit (OCCUPIED) only when the contract
 *     covers today — future-dated and backdated leases leave it untouched.
 *   - Terminating requires the active lease and frees the unit (VACANT).
 *   - Renewing closes the current contract and opens a successor with the
 *     same rent and tenants by default; no new deposit is charged.
 */
@Service
@Transactional(readOnly = true)
public class LeaseService {

    /** Open-ended leases are checked against this horizon for overlaps. */
    private static final LocalDate HORIZON = LocalDate.of(9999, 12, 31);

    private final LeaseRepository leaseRepository;
    private final UnitRepository unitRepository;
    private final TenantRepository tenantRepository;
    private final ChargeRepository chargeRepository;

    public LeaseService(LeaseRepository leaseRepository,
                        UnitRepository unitRepository,
                        TenantRepository tenantRepository,
                        ChargeRepository chargeRepository) {
        this.leaseRepository = leaseRepository;
        this.unitRepository = unitRepository;
        this.tenantRepository = tenantRepository;
        this.chargeRepository = chargeRepository;
    }

    @Transactional(readOnly = true)
    public List<LeaseResponse> findAll() {
        return leaseRepository.findAll().stream()
                .sorted(Comparator.comparing(Lease::getId).reversed())
                .map(LeaseResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public LeaseResponse find(Long id) {
        return LeaseResponse.from(requireLease(id));
    }

    @Transactional
    public LeaseResponse create(CreateLeaseRequest request) {
        Unit unit = requireUnit(request.unitId());
        if (unit.getStatus() == UnitStatus.MAINTENANCE) {
            throw new ConflictException(
                    "Unit " + unit.getId() + " (" + unit.getProperty().getName() + " "
                    + unit.getUnitNumber() + ") is under maintenance; clear it before signing.");
        }
        LocalDate startDate = request.startDate() == null ? LocalDate.now() : request.startDate();
        LocalDate endDate = request.endDate();
        if (endDate != null && endDate.isBefore(startDate)) {
            throw new InvalidRequestException(
                    "endDate (" + endDate + ") precedes startDate (" + startDate + ").");
        }
        LocalDate overlapTo = endDate == null ? HORIZON : endDate;
        if (!leaseRepository.findOverlapping(unit.getId(), startDate, overlapTo).isEmpty()) {
            throw new ConflictException(
                    "Unit " + unit.getId() + " already has a lease overlapping "
                    + startDate + ".." + (endDate == null ? "open-ended" : endDate) + ".");
        }
        BigDecimal rent = request.rentAmount() == null ? unit.getMonthlyRent() : request.rentAmount();
        BigDecimal deposit = request.securityDeposit() == null ? rent : request.securityDeposit();
        if (deposit.signum() < 0) {
            throw new InvalidRequestException("securityDeposit cannot be negative.");
        }
        Lease lease = new Lease(unit, startDate, endDate, rent,
                deposit.signum() == 0 ? null : deposit);
        for (Long tenantId : request.tenantIds()) {
            lease.getTenants().add(requireTenant(tenantId));
        }
        Lease saved = leaseRepository.save(lease);
        // Only occupy when the contract actually covers today; a lease that
        // starts in the future (or ended entirely in the past) leaves the
        // unit in its current state.
        if (lease.isActiveAsOf(LocalDate.now())) {
            unit.setStatus(UnitStatus.OCCUPIED);
        }
        if (deposit.signum() > 0) {
            chargeRepository.save(new Charge(saved, "Security deposit", deposit, startDate));
        }
        return LeaseResponse.from(saved);
    }

    /**
     * Closes the active lease at endDate (today by default, or backdated
     * within the lease term) and frees the unit back to VACANT.
     */
    @Transactional
    public LeaseResponse terminate(Long id, TerminateLeaseRequest request) {
        Lease lease = requireLease(id);
        if (!lease.isActive()) {
            throw new ConflictException("Lease " + id + " is not active; nothing to terminate.");
        }
        LocalDate endDate = request.endDate() == null ? LocalDate.now() : request.endDate();
        if (endDate.isBefore(lease.getStartDate())) {
            throw new InvalidRequestException(
                    "endDate (" + endDate + ") precedes the lease start ("
                    + lease.getStartDate() + ").");
        }
        lease.setEndDate(endDate);
        lease.getUnit().setStatus(UnitStatus.VACANT);
        return LeaseResponse.from(lease);
    }

    /**
     * Closes the current contract (its end date becomes the day before the
     * successor starts) and opens the successor lease. Rent and tenants
     * roll over by default, and the security deposit carries over onto the
     * successor contract — no new deposit charge is raised.
     */
    @Transactional
    public LeaseResponse renew(Long id, RenewLeaseRequest request) {
        Lease current = requireLease(id);
        if (!current.isActive()) {
            throw new ConflictException("Lease " + id + " is not active; nothing to renew.");
        }
        Unit unit = current.getUnit();
        LocalDate startDate = request.startDate() == null ? LocalDate.now().plusDays(1) : request.startDate();
        LocalDate endDate = request.endDate();
        if (endDate != null && endDate.isBefore(startDate)) {
            throw new InvalidRequestException(
                    "endDate (" + endDate + ") precedes startDate (" + startDate + ").");
        }
        if (startDate.minusDays(1).isBefore(current.getStartDate())) {
            throw new InvalidRequestException(
                    "Successor start (" + startDate + ") would end the current lease "
                    + "before it began (" + current.getStartDate() + ").");
        }
        // Close the current contract first (its end date becomes the day
        // before the successor starts, so the two can never overlap), then
        // check the successor against the remaining lease history. If the
        // successor collides, this transaction rolls back and the current
        // contract stays open.
        current.setEndDate(startDate.minusDays(1));
        LocalDate overlapTo = endDate == null ? HORIZON : endDate;
        if (!leaseRepository.findOverlapping(unit.getId(), startDate, overlapTo).isEmpty()) {
            throw new ConflictException(
                    "Unit " + unit.getId() + " already has another lease overlapping "
                    + startDate + ".." + (endDate == null ? "open-ended" : endDate) + ".");
        }
        BigDecimal rent = request.rentAmount() == null ? current.getRentAmount() : request.rentAmount();
        List<Long> tenantIds = request.tenantIds() == null
                ? current.getTenants().stream().map(Tenant::getId).toList()
                : request.tenantIds();
        if (tenantIds.isEmpty()) {
            throw new InvalidRequestException("A renewal needs at least one tenant.");
        }
        // The deposit collected at signing still stands: roll it over onto
        // the successor contract (NULL stays NULL — a waived deposit).
        Lease successor = new Lease(unit, startDate, endDate, rent, current.getSecurityDeposit());
        for (Long tenantId : tenantIds) {
            successor.getTenants().add(requireTenant(tenantId));
        }
        return LeaseResponse.from(leaseRepository.save(successor));
    }

    private Lease requireLease(Long id) {
        return leaseRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Lease " + id + " not found."));
    }

    private Unit requireUnit(Long id) {
        return unitRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Unit " + id + " not found."));
    }

    private Tenant requireTenant(Long id) {
        return tenantRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Tenant " + id + " not found."));
    }
}
