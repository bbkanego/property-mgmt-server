package com.propertymanagement.server.service;

import com.propertymanagement.server.domain.Application;
import com.propertymanagement.server.domain.ApplicationStatus;
import com.propertymanagement.server.domain.Charge;
import com.propertymanagement.server.domain.Lease;
import com.propertymanagement.server.domain.Role;
import com.propertymanagement.server.domain.Tenant;
import com.propertymanagement.server.domain.Unit;
import com.propertymanagement.server.domain.UnitStatus;
import com.propertymanagement.server.domain.User;
import com.propertymanagement.server.exception.ConflictException;
import com.propertymanagement.server.exception.InvalidRequestException;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.repository.ApplicationRepository;
import com.propertymanagement.server.repository.ChargeRepository;
import com.propertymanagement.server.repository.LeaseRepository;
import com.propertymanagement.server.repository.TenantRepository;
import com.propertymanagement.server.repository.UnitRepository;
import com.propertymanagement.server.repository.UserRepository;
import com.propertymanagement.server.security.JwtClaims;
import com.propertymanagement.server.web.dto.ApplicationApprovalResponse;
import com.propertymanagement.server.web.dto.ApplicationResponse;
import com.propertymanagement.server.web.dto.CreateApplicationRequest;
import com.propertymanagement.server.web.dto.LeaseResponse;
import com.propertymanagement.server.web.dto.TenantResponse;
import com.propertymanagement.server.web.dto.UpdateApplicationRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rental application pipeline: prospect files for a unit (SUBMITTED),
 * moves through screening, and either gets rejected, withdrawn, or
 * approved. The applicant is contact details only — no Tenant row exists
 * until approval.
 *
 * Identity: when an APPLICANT-role account files, the new application is
 * linked to that user (applicant_user_id) so the applicant can find it
 * again later; Manager/Admin filings on someone's behalf leave the link
 * null. Reads are role-scoped accordingly — see findAll/find — while the
 * write-side role gating (who may file, review, approve) lives in the
 * @PreAuthorize annotations on ApplicationController.
 *
 * Approving is the big transaction: it converts the applicant into a
 * Tenant, signs an open-ended Lease at the unit's monthly rent (raising
 * the Security Deposit charge), occupies the unit, and flips the
 * application to APPROVED — all atomically.
 */
@Service
@Transactional(readOnly = true)
public class ApplicationService {

    /** Open-ended leases are checked against this horizon for overlaps. */
    private static final LocalDate HORIZON = LocalDate.of(9999, 12, 31);

    private final ApplicationRepository applicationRepository;
    private final UnitRepository unitRepository;
    private final TenantRepository tenantRepository;
    private final LeaseRepository leaseRepository;
    private final ChargeRepository chargeRepository;
    private final UserRepository userRepository;

    public ApplicationService(ApplicationRepository applicationRepository,
                              UnitRepository unitRepository,
                              TenantRepository tenantRepository,
                              LeaseRepository leaseRepository,
                              ChargeRepository chargeRepository,
                              UserRepository userRepository) {
        this.applicationRepository = applicationRepository;
        this.unitRepository = unitRepository;
        this.tenantRepository = tenantRepository;
        this.leaseRepository = leaseRepository;
        this.chargeRepository = chargeRepository;
        this.userRepository = userRepository;
    }

    /**
     * Every application, newest first. Applicant accounts only see the
     * applications they filed (the applicant_user_id link); Manager, Admin
     * and Viewer see all of them — including on-behalf filings whose link
     * is null, which applicants cannot see.
     */
    public List<ApplicationResponse> findAll(JwtClaims claims) {
        Long applicantId = applicantIdIfApplicant(claims);
        return applicationRepository.findAll().stream()
                .filter(application -> applicantId == null
                        || (application.getApplicantUser() != null
                                && applicantId.equals(application.getApplicantUser().getId())))
                .sorted(Comparator.comparing(Application::getCreatedAt).reversed())
                .map(ApplicationResponse::from)
                .toList();
    }

    /**
     * One application. An Applicant asking for an application that is not
     * theirs gets "not found" rather than "forbidden" — 404 keeps the
     * existence of other applicants' filings private.
     */
    public ApplicationResponse find(Long id, JwtClaims claims) {
        Application application = requireApplication(id);
        Long applicantId = applicantIdIfApplicant(claims);
        if (applicantId != null
                && (application.getApplicantUser() == null
                        || !applicantId.equals(application.getApplicantUser().getId()))) {
            throw new NotFoundException("Application " + id + " not found.");
        }
        return ApplicationResponse.from(application);
    }

    /**
     * Files an application for a unit. An APPLICANT caller is linked to the
     * filing user so the application is theirs to read; Manager/Admin
     * filing on behalf leaves the link null (the applicant stays contact
     * details only).
     */
    @Transactional
    public ApplicationResponse create(CreateApplicationRequest request, JwtClaims claims) {
        Unit unit = unitRepository.findById(request.unitId())
                .orElseThrow(() -> new NotFoundException(
                        "Unit " + request.unitId() + " not found."));
        Application application = new Application(unit, request.applicantName());
        application.setApplicantEmail(request.applicantEmail());
        application.setApplicantPhone(request.applicantPhone());
        // Intake details collected at filing — each NULL when the applicant
        // skipped it (mirrors the optional contact-details policy).
        application.setDesiredMoveInDate(request.desiredMoveInDate());
        application.setHouseholdAdults(request.householdAdults());
        application.setHouseholdChildren(request.householdChildren());
        application.setHouseholdPets(request.householdPets());
        application.setEmployer(request.employer());
        application.setAnnualIncome(request.annualIncome());
        application.setEmergencyContactName(request.emergencyContactName());
        application.setEmergencyContactRelationship(request.emergencyContactRelationship());
        application.setEmergencyContactPhone(request.emergencyContactPhone());
        Long applicantId = applicantIdIfApplicant(claims);
        if (applicantId != null) {
            User applicant = userRepository.findById(applicantId)
                    .orElseThrow(() -> new NotFoundException(
                            "User " + applicantId + " not found."));
            application.setApplicantUser(applicant);
        }
        return ApplicationResponse.from(applicationRepository.save(application));
    }

    /**
     * Pipeline move and/or contact-detail update. Terminal applications
     * (APPROVED, REJECTED, WITHDRAWN) cannot change at all; the status
     * pattern only allows SCREENING, REJECTED and WITHDRAWN here —
     * APPROVED goes through the dedicated approve endpoint. Omitted
     * (null) fields are left unchanged.
     */
    @Transactional
    public ApplicationResponse update(Long id, UpdateApplicationRequest request) {
        Application application = requireApplication(id);
        if (isTerminal(application.getStatus())) {
            throw new ConflictException(
                    "Application " + id + " is already "
                    + application.getStatus().name() + " and cannot change.");
        }
        if (request.status() != null) {
            ApplicationStatus parsed;
            try {
                parsed = ApplicationStatus.valueOf(request.status().trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new InvalidRequestException(
                        "Application status must be one of SCREENING, REJECTED, WITHDRAWN.");
            }
            // Defense in depth (the DTO pattern already blocks this): only
            // the approve endpoint may set APPROVED — it creates the Tenant
            // and Lease in one transaction, which a bare status flip would
            // skip.
            if (parsed == ApplicationStatus.APPROVED) {
                throw new InvalidRequestException(
                        "APPROVED requires the approve endpoint; status must be one "
                        + "of SCREENING, REJECTED, WITHDRAWN.");
            }
            application.setStatus(parsed);
        }
        if (request.applicantEmail() != null) {
            application.setApplicantEmail(request.applicantEmail());
        }
        if (request.applicantPhone() != null) {
            application.setApplicantPhone(request.applicantPhone());
        }
        return ApplicationResponse.from(applicationRepository.save(application));
    }

    /**
     * Approves a SUBMITTED or SCREENING application in one transaction:
     * creates the Tenant from the applicant's details, signs an open-ended
     * lease at the unit's monthly rent (raising the Security Deposit
     * charge), occupies the unit, and marks the application APPROVED.
     * Blocked when the unit is under maintenance or already under lease.
     */
    @Transactional
    public ApplicationApprovalResponse approve(Long id) {
        Application application = requireApplication(id);
        if (application.getStatus() != ApplicationStatus.SUBMITTED
                && application.getStatus() != ApplicationStatus.SCREENING) {
            throw new ConflictException(
                    "Only SUBMITTED or SCREENING applications can be approved; "
                    + "application " + id + " is " + application.getStatus().name() + ".");
        }
        Unit unit = application.getUnit();
        if (unit.getStatus() == UnitStatus.MAINTENANCE) {
            throw new ConflictException(
                    "Unit " + unit.getId() + " (" + unit.getProperty().getName() + " "
                    + unit.getUnitNumber() + ") is under maintenance; clear it before approving.");
        }
        if (!leaseRepository.findOverlapping(unit.getId(), LocalDate.now(), HORIZON).isEmpty()) {
            throw new ConflictException(
                    "Unit " + unit.getId() + " is already under lease; terminate the current "
                    + "lease before approving another application.");
        }
        Tenant tenant = tenantRepository.save(new Tenant(
                application.getApplicantName(),
                application.getApplicantEmail(),
                application.getApplicantPhone()));
        BigDecimal rent = unit.getMonthlyRent();
        // The deposit due at approval equals the monthly rent; record it on
        // the contract (NULL only when rent is zero, i.e. waived) so the
        // lease doesn't falsely read as deposit-free.
        BigDecimal deposit = rent.signum() > 0 ? rent : null;
        Lease lease = new Lease(unit, LocalDate.now(), null, rent, deposit);
        lease.getTenants().add(tenant);
        Lease savedLease = leaseRepository.save(lease);
        unit.setStatus(UnitStatus.OCCUPIED);
        if (deposit != null) {
            chargeRepository.save(new Charge(savedLease, "Security deposit", deposit, LocalDate.now()));
        }
        application.setStatus(ApplicationStatus.APPROVED);
        return new ApplicationApprovalResponse(
                ApplicationResponse.from(application),
                TenantResponse.from(tenant),
                LeaseResponse.from(savedLease));
    }

    private Application requireApplication(Long id) {
        return applicationRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Application " + id + " not found."));
    }

    /**
     * The caller's users.id when their token carries the APPLICANT role,
     * null for every other role. The JwtAuthenticationFilter normalizes
     * pre-upgrade (role-less) tokens to VIEWER, so claims.role() is never
     * null here; the constant-first equals is null-safe regardless.
     */
    private static Long applicantIdIfApplicant(JwtClaims claims) {
        return Role.APPLICANT.name().equals(claims.role())
                ? Long.valueOf(claims.subject())
                : null;
    }

    private boolean isTerminal(ApplicationStatus status) {
        return status == ApplicationStatus.APPROVED
                || status == ApplicationStatus.REJECTED
                || status == ApplicationStatus.WITHDRAWN;
    }
}
