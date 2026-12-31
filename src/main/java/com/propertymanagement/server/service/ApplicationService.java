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
import java.util.LinkedHashSet;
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

    /**
     * The fixed reason labels behind a REJECTED or WITHDRAWN decision —
     * the client's multi-select dropdowns offer exactly these, and any
     * other label is a 400. The sets are part of the wire contract with
     * the UI; change them here and there together.
     */
    private static final List<String> REJECT_REASONS = List.of(
            "Bad Credit", "Background Check Failed", "Income Insufficient", "Visa/Citizenship Issues");
    private static final List<String> WITHDRAW_REASONS = List.of(
            "Applicant backed out", "Non availability of Units");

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
        // The SSN is required at filing (enforced by the DTO's @Valid);
        // dashes are stripped so the stored value is always the bare 9
        // digits (the converter encrypts it at rest, and it is never
        // echoed in responses). The null branch keeps direct service
        // callers (unit tests) working without the web-layer validation.
        String ssn = request.ssn();
        application.setSsn(ssn == null ? null : ssn.replace("-", ""));
        // Remaining intake details collected at filing — each NULL when the
        // applicant skipped it.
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
     *
     * Review capture: moving to REJECTED or WITHDRAWN must carry a
     * review comment and at least one reason from that status's fixed
     * label set (see captureReview); the fields are refused on any
     * other move — they only make sense with a decision.
     */
    @Transactional
    public ApplicationResponse update(Long id, UpdateApplicationRequest request) {
        Application application = requireApplication(id);
        if (isTerminal(application.getStatus())) {
            throw new ConflictException(
                    "Application " + id + " is already "
                    + application.getStatus().name() + " and cannot change.");
        }
        // Resolve the target status first (parse errors and the bare-
        // APPROVED guard still fire before anything is mutated), then
        // validate the review record, then apply — so a rejected update
        // leaves the entity exactly as it was.
        ApplicationStatus target = application.getStatus();
        if (request.status() != null) {
            try {
                target = ApplicationStatus.valueOf(request.status().trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new InvalidRequestException(
                        "Application status must be one of SCREENING, REJECTED, WITHDRAWN.");
            }
            // Defense in depth (the DTO pattern already blocks this): only
            // the approve endpoint may set APPROVED — it creates the Tenant
            // and Lease in one transaction, which a bare status flip would
            // skip.
            if (target == ApplicationStatus.APPROVED) {
                throw new InvalidRequestException(
                        "APPROVED requires the approve endpoint; status must be one "
                        + "of SCREENING, REJECTED, WITHDRAWN.");
            }
        }
        captureReview(application, target, request);
        if (request.status() != null) {
            application.setStatus(target);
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
     * The review record for a decision. REJECTED and WITHDRAWN require a
     * non-blank comment and at least one reason from the status's fixed
     * label set (anything else is a 400 — the labels are the wire contract
     * with the client's multi-select dropdowns). Duplicate selections
     * collapse and the surviving labels are joined with ", " for storage;
     * the comment is stored trimmed. On any other move the fields are not
     * accepted at all — a review comment without a decision says nothing.
     */
    private static void captureReview(Application application, ApplicationStatus target,
                                      UpdateApplicationRequest request) {
        boolean decision = target == ApplicationStatus.REJECTED
                || target == ApplicationStatus.WITHDRAWN;
        if (!decision) {
            if (request.reviewComment() != null || request.reviewReasons() != null) {
                throw new InvalidRequestException(
                        "Review comment and reasons are only accepted when the "
                        + "application is rejected or withdrawn.");
            }
            return;
        }
        String action = target == ApplicationStatus.REJECTED ? "reject" : "withdraw";
        String comment = request.reviewComment();
        if (comment == null || comment.isBlank()) {
            throw new InvalidRequestException(
                    "A review comment is required to " + action + " an application.");
        }
        List<String> reasons = request.reviewReasons();
        if (reasons == null || reasons.isEmpty()) {
            throw new InvalidRequestException(
                    "At least one reason is required to " + action + " an application.");
        }
        List<String> allowed = target == ApplicationStatus.REJECTED
                ? REJECT_REASONS : WITHDRAW_REASONS;
        LinkedHashSet<String> picked = new LinkedHashSet<>();
        for (String reason : reasons) {
            String trimmed = reason == null ? "" : reason.trim();
            if (trimmed.isEmpty() || !allowed.contains(trimmed)) {
                throw new InvalidRequestException(
                        "Unknown reason \"" + trimmed + "\"; reasons to " + action
                        + " are: " + String.join(", ", allowed) + ".");
            }
            picked.add(trimmed);
        }
        application.setReviewComment(comment.trim());
        application.setReviewReasons(String.join(", ", picked));
    }

    /**
     * Approves a SUBMITTED or SCREENING application in one transaction:
     * creates the Tenant from the applicant's details, signs an open-ended
     * lease at the unit's monthly rent (raising the Security Deposit
     * charge), occupies the unit, and marks the application APPROVED.
     * Blocked when the unit is under maintenance or already under lease.
     *
     * comment is the optional approval note captured with the decision —
     * stored trimmed on review_comment when non-blank, NULL otherwise
     * (approval, unlike reject/withdraw, does not require one; a body-less
     * approve stays valid for backward compatibility).
     */
    @Transactional
    public ApplicationApprovalResponse approve(Long id, String comment) {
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
        if (comment != null && !comment.isBlank()) {
            application.setReviewComment(comment.trim());
        }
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
