package com.propertymanagement.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.propertymanagement.server.domain.Application;
import com.propertymanagement.server.domain.ApplicationStatus;
import com.propertymanagement.server.domain.Charge;
import com.propertymanagement.server.domain.Lease;
import com.propertymanagement.server.domain.Property;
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
import com.propertymanagement.server.web.dto.UpdateApplicationRequest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * The application pipeline: filing records contact + intake details (move-in
 * date, household, employment, emergency contact — no Tenant row until
 * approval), screening moves are guarded against terminal
 * applications — and against a bare APPROVED flip, which would skip the
 * Tenant/Lease/deposit transaction — and approve() is the atomic conversion
 * of an applicant into tenant + lease + deposit charge + occupied unit.
 */
@ExtendWith(MockitoExtension.class)
class ApplicationServiceTest {

    @Mock
    ApplicationRepository applicationRepository;

    @Mock
    UnitRepository unitRepository;

    @Mock
    TenantRepository tenantRepository;

    @Mock
    LeaseRepository leaseRepository;

    @Mock
    ChargeRepository chargeRepository;

    @Mock
    UserRepository userRepository;

    private ApplicationService service() {
        return new ApplicationService(applicationRepository, unitRepository,
                tenantRepository, leaseRepository, chargeRepository, userRepository);
    }

    /** Claims as the auth filter would deliver them; role is the plain string. */
    private JwtClaims claims(String role, String subject) {
        return new JwtClaims(subject, subject, null, "read", role,
                Instant.now(), Instant.now().plusSeconds(300));
    }

    private User applicantUser(long id) {
        return EntityIds.withId(new User("applicant" + id,
                "applicant" + id + "@example.com", "hash", Role.APPLICANT), id);
    }

    private Unit unitIn(UnitStatus status, BigDecimal rent) {
        return EntityIds.withId(new Unit(new Property("Maple Court Apartments", "12 Maple Court", 24, "active"),
                "101", 2, new BigDecimal("2.0"), rent, status), 1L);
    }

    private Unit vacantUnit() {
        return unitIn(UnitStatus.VACANT, new BigDecimal("1800.00"));
    }

    private Application submittedApplication(Unit unit) {
        Application application = EntityIds.withId(new Application(unit, "Jordan Reyes"), 1L);
        // findAll sorts by createdAt; @PrePersist never fires on fixtures,
        // so stamp the audit timestamp JPA would set at persist time.
        EntityIds.withCreatedAt(application, Instant.now());
        application.setApplicantEmail("jordan@example.com");
        application.setApplicantPhone("555-0100");
        return application;
    }

    @Test
    void createFilesApplicationWithoutCreatingTenant() {
        Unit unit = vacantUnit();
        when(unitRepository.findById(1L)).thenReturn(Optional.of(unit));
        when(applicationRepository.save(any(Application.class))).thenAnswer(inv -> inv.getArgument(0));

        // Manager filing on behalf: no user link — the applicant stays
        // contact details only.
        ApplicationResponse response = service().create(new CreateApplicationRequest(
                1L, "Jordan Reyes", "jordan@example.com", "555-0100",
                null, null, null, null, null, null, null, null, null, null),
                claims("MANAGER", "2"));

        ArgumentCaptor<Application> saved = ArgumentCaptor.forClass(Application.class);
        verify(applicationRepository).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(ApplicationStatus.SUBMITTED);
        assertThat(saved.getValue().getApplicantName()).isEqualTo("Jordan Reyes");
        assertThat(saved.getValue().getApplicantEmail()).isEqualTo("jordan@example.com");
        assertThat(saved.getValue().getApplicantPhone()).isEqualTo("555-0100");
        assertThat(saved.getValue().getUnit()).isSameAs(unit);
        assertThat(saved.getValue().getApplicantUser()).isNull();
        // Filing never touches tenants, leases, charges or users.
        verifyNoInteractions(tenantRepository, leaseRepository, chargeRepository, userRepository);
        assertThat(response.status()).isEqualTo("SUBMITTED");
        assertThat(response.unitNumber()).isEqualTo("101");
    }

    @Test
    void createStoresIntakeDetails() {
        Unit unit = vacantUnit();
        when(unitRepository.findById(1L)).thenReturn(Optional.of(unit));
        when(applicationRepository.save(any(Application.class))).thenAnswer(inv -> inv.getArgument(0));

        // Filing carries the intake groups: move-in date, household,
        // employment, emergency contact.
        ApplicationResponse response = service().create(new CreateApplicationRequest(
                1L, "Jordan Reyes", null, null,
                LocalDate.of(2027, 1, 15), 2, 1, 1,
                "Acme Logistics", new BigDecimal("72000.00"),
                "Priya Reyes", "sister", "555-0111", "123-45-6789"),
                claims("MANAGER", "2"));

        ArgumentCaptor<Application> saved = ArgumentCaptor.forClass(Application.class);
        verify(applicationRepository).save(saved.capture());
        assertThat(saved.getValue().getDesiredMoveInDate()).isEqualTo(LocalDate.of(2027, 1, 15));
        assertThat(saved.getValue().getHouseholdAdults()).isEqualTo(2);
        assertThat(saved.getValue().getHouseholdChildren()).isEqualTo(1);
        assertThat(saved.getValue().getHouseholdPets()).isEqualTo(1);
        assertThat(saved.getValue().getEmployer()).isEqualTo("Acme Logistics");
        assertThat(saved.getValue().getAnnualIncome()).isEqualByComparingTo("72000.00");
        assertThat(saved.getValue().getEmergencyContactName()).isEqualTo("Priya Reyes");
        assertThat(saved.getValue().getEmergencyContactRelationship()).isEqualTo("sister");
        assertThat(saved.getValue().getEmergencyContactPhone()).isEqualTo("555-0111");
        // SSN dashes are stripped before storage (SsnConverter encrypts the
        // bare 9 digits at rest).
        assertThat(saved.getValue().getSsn()).isEqualTo("123456789");
        // …and they come back on the response.
        assertThat(response.desiredMoveInDate()).isEqualTo(LocalDate.of(2027, 1, 15));
        assertThat(response.householdAdults()).isEqualTo(2);
        assertThat(response.employer()).isEqualTo("Acme Logistics");
        assertThat(response.annualIncome()).isEqualByComparingTo("72000.00");
        assertThat(response.emergencyContactName()).isEqualTo("Priya Reyes");
    }

    @Test
    void createByApplicantLinksFilingToTheCaller() {
        Unit unit = vacantUnit();
        User me = applicantUser(4L);
        when(unitRepository.findById(1L)).thenReturn(Optional.of(unit));
        when(userRepository.findById(4L)).thenReturn(Optional.of(me));
        when(applicationRepository.save(any(Application.class))).thenAnswer(inv -> inv.getArgument(0));

        service().create(new CreateApplicationRequest(
                1L, "Jordan Reyes", "jordan@example.com", "555-0100",
                null, null, null, null, null, null, null, null, null, null),
                claims("APPLICANT", "4"));

        ArgumentCaptor<Application> saved = ArgumentCaptor.forClass(Application.class);
        verify(applicationRepository).save(saved.capture());
        assertThat(saved.getValue().getApplicantUser()).isSameAs(me);
    }

    @Test
    void createByApplicantWithUnknownUserNotFound() {
        Unit unit = vacantUnit();
        when(unitRepository.findById(1L)).thenReturn(Optional.of(unit));
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().create(new CreateApplicationRequest(
                1L, "Jordan Reyes", null, null,
                null, null, null, null, null, null, null, null, null, null),
                claims("APPLICANT", "99")))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("User 99 not found");
        verify(applicationRepository, never()).save(any(Application.class));
    }

    @Test
    void createWithUnknownUnitNotFound() {
        when(unitRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service().create(new CreateApplicationRequest(
                99L, "Jordan Reyes", null, null,
                null, null, null, null, null, null, null, null, null, null),
                claims("MANAGER", "2")))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Unit 99 not found");
    }

    @Test
    void findAllShowsEverythingToManagersAndViewers() {
        Unit unit = vacantUnit();
        Application mine = submittedApplication(unit);
        mine.setApplicantUser(applicantUser(4L));
        Application onBehalf = submittedApplication(unit); // NULL-linked
        when(applicationRepository.findAll()).thenReturn(List.of(mine, onBehalf));

        assertThat(service().findAll(claims("MANAGER", "2")))
                .extracting(ApplicationResponse::id)
                .containsExactly(1L, 1L);
        assertThat(service().findAll(claims("VIEWER", "3"))).hasSize(2);
    }

    @Test
    void findAllByApplicantSeesOnlyOwnFilings() {
        Unit unit = vacantUnit();
        Application mine = submittedApplication(unit);
        mine.setApplicantUser(applicantUser(4L));
        Application onBehalf = submittedApplication(unit); // NULL: invisible
        Application theirs = submittedApplication(unit);
        theirs.setApplicantUser(applicantUser(7L));
        when(applicationRepository.findAll()).thenReturn(List.of(mine, onBehalf, theirs));

        assertThat(service().findAll(claims("APPLICANT", "4")))
                .extracting(ApplicationResponse::applicantName)
                .containsExactly("Jordan Reyes");
    }

    @Test
    void findLetsApplicantReadOwnFiling() {
        Unit unit = vacantUnit();
        Application mine = submittedApplication(unit);
        mine.setApplicantUser(applicantUser(4L));
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(mine));

        assertThat(service().find(1L, claims("APPLICANT", "4")).id()).isEqualTo(1L);
    }

    @Test
    void findByApplicantHidesForeignAndUnlinkedFilings() {
        Unit unit = vacantUnit();
        Application theirs = submittedApplication(unit);
        theirs.setApplicantUser(applicantUser(7L));
        Application onBehalf = submittedApplication(unit); // NULL-linked
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(theirs));
        when(applicationRepository.findById(2L)).thenReturn(Optional.of(onBehalf));

        // 404, not 403 — other applicants' filings stay private.
        assertThatThrownBy(() -> service().find(1L, claims("APPLICANT", "4")))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Application 1 not found");
        assertThatThrownBy(() -> service().find(2L, claims("APPLICANT", "4")))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Application 2 not found");
    }

    @Test
    void findIsUnscopedForManagersAndViewers() {
        Unit unit = vacantUnit();
        Application theirs = submittedApplication(unit);
        theirs.setApplicantUser(applicantUser(7L));
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(theirs));

        assertThat(service().find(1L, claims("MANAGER", "2")).id()).isEqualTo(1L);
        assertThat(service().find(1L, claims("VIEWER", "3")).id()).isEqualTo(1L);
    }

    @Test
    void updateMovesApplicationToScreening() {
        Unit unit = vacantUnit();
        Application application = submittedApplication(unit);
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));
        when(applicationRepository.save(any(Application.class))).thenAnswer(inv -> inv.getArgument(0));

        ApplicationResponse response = service().update(1L, new UpdateApplicationRequest(
                "SCREENING", null, null, null, null));

        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.SCREENING);
        assertThat(response.status()).isEqualTo("SCREENING");
        verifyNoInteractions(tenantRepository, leaseRepository, chargeRepository);
    }

    @Test
    void updateStatusIsCaseInsensitive() {
        Unit unit = vacantUnit();
        Application application = submittedApplication(unit);
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));
        when(applicationRepository.save(any(Application.class))).thenAnswer(inv -> inv.getArgument(0));

        service().update(1L, new UpdateApplicationRequest(" rejected ", null, null,
                "Did not clear screening", List.of("Bad Credit")));

        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.REJECTED);
    }

    @Test
    void updateRejectsUnknownStatus() {
        Unit unit = vacantUnit();
        Application application = submittedApplication(unit);
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));

        assertThatThrownBy(() -> service().update(1L, new UpdateApplicationRequest("PENDING", null, null, null, null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("SCREENING, REJECTED, WITHDRAWN");
        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.SUBMITTED);
    }

    @Test
    void updateRefusesBareApprovedFlip() {
        // The DTO pattern blocks APPROVED at the API boundary; the service
        // guard is defense in depth — approving must go through the
        // endpoint that creates the Tenant, Lease and deposit charge.
        Unit unit = vacantUnit();
        Application application = submittedApplication(unit);
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));

        assertThatThrownBy(() -> service().update(1L, new UpdateApplicationRequest("APPROVED", null, null, null, null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("approve endpoint");
        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.SUBMITTED);
        verifyNoInteractions(tenantRepository, leaseRepository, chargeRepository);
    }

    @Test
    void updateTerminalApplicationConflicts() {
        Unit unit = vacantUnit();
        Application application = submittedApplication(unit);
        application.setStatus(ApplicationStatus.REJECTED);
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));

        assertThatThrownBy(() -> service().update(1L, new UpdateApplicationRequest("SCREENING", null, null, null, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already REJECTED");
    }

    @Test
    void updateCanRefreshContactDetailsOnly() {
        Unit unit = vacantUnit();
        Application application = submittedApplication(unit);
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));
        when(applicationRepository.save(any(Application.class))).thenAnswer(inv -> inv.getArgument(0));

        ApplicationResponse response = service().update(1L,
                new UpdateApplicationRequest(null, "new@example.com", "555-9999", null, null));

        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.SUBMITTED);
        assertThat(application.getApplicantEmail()).isEqualTo("new@example.com");
        assertThat(application.getApplicantPhone()).isEqualTo("555-9999");
        assertThat(response.applicantEmail()).isEqualTo("new@example.com");
    }

    @Test
    void updateRejectRequiresCommentAndReasons() {
        Unit unit = vacantUnit();
        Application application = submittedApplication(unit);
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));

        // No comment — refused, and nothing is mutated (the review check
        // runs before the status flip).
        assertThatThrownBy(() -> service().update(1L, new UpdateApplicationRequest(
                "REJECTED", null, null, null, List.of("Bad Credit"))))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("review comment is required");
        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.SUBMITTED);
        assertThat(application.getReviewComment()).isNull();
        assertThat(application.getReviewReasons()).isNull();

        // Comment but no reasons.
        assertThatThrownBy(() -> service().update(1L, new UpdateApplicationRequest(
                "REJECTED", null, null, "Did not clear screening", null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("At least one reason");

        // A withdraw-only label on a rejection is not in the reject set.
        assertThatThrownBy(() -> service().update(1L, new UpdateApplicationRequest(
                "REJECTED", null, null, "Did not clear screening",
                List.of("Applicant backed out"))))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("Unknown reason");
        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.SUBMITTED);
    }

    @Test
    void updateRejectStoresTheReviewRecord() {
        Unit unit = vacantUnit();
        Application application = submittedApplication(unit);
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));
        when(applicationRepository.save(any(Application.class))).thenAnswer(inv -> inv.getArgument(0));

        // Labels are trimmed, duplicate selections collapse, and the
        // comment is stored trimmed.
        ApplicationResponse response = service().update(1L, new UpdateApplicationRequest(
                "REJECTED", null, null, "  Income too low for this unit.  ",
                List.of("Income Insufficient", " Income Insufficient ", "Bad Credit")));

        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.REJECTED);
        assertThat(application.getReviewComment()).isEqualTo("Income too low for this unit.");
        assertThat(application.getReviewReasons()).isEqualTo("Income Insufficient, Bad Credit");
        assertThat(response.status()).isEqualTo("REJECTED");
    }

    @Test
    void updateWithdrawStoresTheReviewRecord() {
        Unit unit = vacantUnit();
        Application application = submittedApplication(unit);
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));
        when(applicationRepository.save(any(Application.class))).thenAnswer(inv -> inv.getArgument(0));

        service().update(1L, new UpdateApplicationRequest(
                "WITHDRAWN", null, null, "Applicant took a place elsewhere.",
                List.of("Applicant backed out")));

        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.WITHDRAWN);
        assertThat(application.getReviewComment()).isEqualTo("Applicant took a place elsewhere.");
        assertThat(application.getReviewReasons()).isEqualTo("Applicant backed out");
    }

    @Test
    void updateRefusesReviewFieldsWithoutADecision() {
        Unit unit = vacantUnit();
        Application application = submittedApplication(unit);
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));

        // A comment on a SCREENING move — or reasons on a contact-only
        // patch — says nothing about a decision; both are refused.
        assertThatThrownBy(() -> service().update(1L, new UpdateApplicationRequest(
                "SCREENING", null, null, "Looks promising", null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("only accepted when the");
        assertThatThrownBy(() -> service().update(1L, new UpdateApplicationRequest(
                null, null, null, null, List.of("Bad Credit"))))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("only accepted when the");
        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.SUBMITTED);
        assertThat(application.getReviewComment()).isNull();
        assertThat(application.getReviewReasons()).isNull();
    }

    @Test
    void updateUnknownApplicationNotFound() {
        when(applicationRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service().update(99L, new UpdateApplicationRequest("SCREENING", null, null, null, null)))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Application 99 not found");
    }

    @Test
    void approveConvertsApplicantIntoTenantLeaseAndDeposit() {
        Unit unit = vacantUnit();
        Application application = submittedApplication(unit);
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));
        when(leaseRepository.findOverlapping(org.mockito.ArgumentMatchers.eq(unit.getId()),
                any(), any())).thenReturn(List.of());
        when(tenantRepository.save(any(Tenant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(leaseRepository.save(any(Lease.class))).thenAnswer(inv -> inv.getArgument(0));
        when(chargeRepository.save(any(Charge.class))).thenAnswer(inv -> inv.getArgument(0));

        ApplicationApprovalResponse result = service().approve(1L, null);

        // Tenant converted from the applicant's contact details.
        ArgumentCaptor<Tenant> savedTenant = ArgumentCaptor.forClass(Tenant.class);
        verify(tenantRepository).save(savedTenant.capture());
        assertThat(savedTenant.getValue().getName()).isEqualTo("Jordan Reyes");
        assertThat(savedTenant.getValue().getEmail()).isEqualTo("jordan@example.com");
        assertThat(savedTenant.getValue().getPhone()).isEqualTo("555-0100");

        // Open-ended lease at the unit's monthly rent, one month deposit.
        ArgumentCaptor<Lease> savedLease = ArgumentCaptor.forClass(Lease.class);
        verify(leaseRepository).save(savedLease.capture());
        Lease lease = savedLease.getValue();
        assertThat(lease.getStartDate()).isEqualTo(LocalDate.now());
        assertThat(lease.getEndDate()).isNull();
        assertThat(lease.getRentAmount()).isEqualByComparingTo("1800.00");
        assertThat(lease.getSecurityDeposit()).isEqualByComparingTo("1800.00");
        assertThat(lease.getTenants()).containsExactly(savedTenant.getValue());

        // Deposit charge raised under the saved lease.
        ArgumentCaptor<Charge> savedCharge = ArgumentCaptor.forClass(Charge.class);
        verify(chargeRepository).save(savedCharge.capture());
        assertThat(savedCharge.getValue().getDescription()).isEqualTo("Security deposit");
        assertThat(savedCharge.getValue().getAmount()).isEqualByComparingTo("1800.00");
        assertThat(savedCharge.getValue().getLease()).isSameAs(lease);

        // Unit occupied, application approved — all in this transaction.
        assertThat(unit.getStatus()).isEqualTo(UnitStatus.OCCUPIED);
        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.APPROVED);
        // No comment supplied — none stored (approval does not require one).
        assertThat(application.getReviewComment()).isNull();

        assertThat(result.application().status()).isEqualTo("APPROVED");
        assertThat(result.tenant().name()).isEqualTo("Jordan Reyes");
        assertThat(result.lease().active()).isTrue();
        assertThat(result.lease().securityDeposit()).isEqualByComparingTo("1800.00");
    }

    @Test
    void approveAcceptsApplicationsInScreening() {
        Unit unit = vacantUnit();
        Application application = submittedApplication(unit);
        application.setStatus(ApplicationStatus.SCREENING);
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));
        when(leaseRepository.findOverlapping(org.mockito.ArgumentMatchers.eq(unit.getId()),
                any(), any())).thenReturn(List.of());
        when(tenantRepository.save(any(Tenant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(leaseRepository.save(any(Lease.class))).thenAnswer(inv -> inv.getArgument(0));
        when(chargeRepository.save(any(Charge.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(service().approve(1L, null).application().status()).isEqualTo("APPROVED");
    }

    @Test
    void approveStoresTheReviewerCommentWhenGiven() {
        Unit unit = vacantUnit();
        Application application = submittedApplication(unit);
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));
        when(leaseRepository.findOverlapping(org.mockito.ArgumentMatchers.eq(unit.getId()),
                any(), any())).thenReturn(List.of());
        when(tenantRepository.save(any(Tenant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(leaseRepository.save(any(Lease.class))).thenAnswer(inv -> inv.getArgument(0));
        when(chargeRepository.save(any(Charge.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(service().approve(1L, "  Solid references, income checks out.  ")
                .application().status()).isEqualTo("APPROVED");
        // Stored trimmed; reasons stay NULL (approval carries no reasons).
        assertThat(application.getReviewComment()).isEqualTo("Solid references, income checks out.");
        assertThat(application.getReviewReasons()).isNull();
    }

    @Test
    void approveOfTerminalApplicationConflicts() {
        Unit unit = vacantUnit();
        Application application = submittedApplication(unit);
        application.setStatus(ApplicationStatus.WITHDRAWN);
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));

        assertThatThrownBy(() -> service().approve(1L, null))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Only SUBMITTED or SCREENING");
        verifyNoInteractions(tenantRepository, leaseRepository, chargeRepository);
    }

    @Test
    void approveOnMaintenanceUnitConflicts() {
        Unit unit = unitIn(UnitStatus.MAINTENANCE, new BigDecimal("1800.00"));
        Application application = submittedApplication(unit);
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));

        assertThatThrownBy(() -> service().approve(1L, null))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("under maintenance");
        verifyNoInteractions(tenantRepository, leaseRepository, chargeRepository);
    }

    @Test
    void approveOverOccupiedUnitConflicts() {
        Unit unit = vacantUnit();
        Application application = submittedApplication(unit);
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));
        when(leaseRepository.findOverlapping(org.mockito.ArgumentMatchers.eq(unit.getId()),
                any(), any()))
                .thenReturn(List.of(new Lease(unit, LocalDate.now().minusDays(5), null,
                        new BigDecimal("1800.00"))));

        assertThatThrownBy(() -> service().approve(1L, null))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already under lease");
        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.SUBMITTED);
        verifyNoInteractions(tenantRepository, chargeRepository);
    }

    @Test
    void approveZeroRentUnitWaivesDepositWithoutCharge() {
        Unit unit = unitIn(UnitStatus.VACANT, BigDecimal.ZERO);
        Application application = submittedApplication(unit);
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(application));
        when(leaseRepository.findOverlapping(org.mockito.ArgumentMatchers.eq(unit.getId()),
                any(), any())).thenReturn(List.of());
        when(tenantRepository.save(any(Tenant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(leaseRepository.save(any(Lease.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(service().approve(1L, null).lease().securityDeposit()).isNull();

        ArgumentCaptor<Lease> savedLease = ArgumentCaptor.forClass(Lease.class);
        verify(leaseRepository).save(savedLease.capture());
        assertThat(savedLease.getValue().getSecurityDeposit()).isNull();
        assertThat(unit.getStatus()).isEqualTo(UnitStatus.OCCUPIED);
        verify(chargeRepository, never()).save(any(Charge.class));
    }

    @Test
    void approveUnknownApplicationNotFound() {
        when(applicationRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service().approve(99L, null))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Application 99 not found");
    }
}
