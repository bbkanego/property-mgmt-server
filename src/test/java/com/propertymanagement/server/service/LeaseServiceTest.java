package com.propertymanagement.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.propertymanagement.server.domain.Charge;
import com.propertymanagement.server.domain.Lease;
import com.propertymanagement.server.domain.Property;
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
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Lease lifecycle rules that the schema cannot express: maintenance units
 * refuse leases, overlapping contracts are rejected, deposit charges are
 * raised (or waived) at signing, occupancy tracks contracts that cover
 * today, terminate frees the unit, and renew rolls rent/tenants/deposit
 * onto the successor without re-charging the deposit.
 */
@ExtendWith(MockitoExtension.class)
class LeaseServiceTest {

    @Mock
    LeaseRepository leaseRepository;

    @Mock
    UnitRepository unitRepository;

    @Mock
    TenantRepository tenantRepository;

    @Mock
    ChargeRepository chargeRepository;

    private LeaseService service() {
        return new LeaseService(leaseRepository, unitRepository, tenantRepository, chargeRepository);
    }

    private Property fixtureProperty() {
        return new Property("Maple Court Apartments", "12 Maple Court", 24, "active");
    }

    private Unit unitIn(UnitStatus status) {
        return EntityIds.withId(new Unit(fixtureProperty(), "101", 2, new BigDecimal("2.0"),
                new BigDecimal("1800.00"), status), 1L);
    }

    private Unit vacantUnit() {
        return unitIn(UnitStatus.VACANT);
    }

    private Tenant tenant(Long id, String name, String email, String phone) {
        return EntityIds.withId(new Tenant(name, email, phone), id);
    }

    @Test
    void createSignsLeaseAtUnitRentAndChargesDeposit() {
        Unit unit = vacantUnit();
        Tenant tenant = tenant(7L, "Jordan Reyes", "jordan@example.com", "555-0100");
        when(unitRepository.findById(1L)).thenReturn(Optional.of(unit));
        when(tenantRepository.findById(7L)).thenReturn(Optional.of(tenant));
        when(leaseRepository.findOverlapping(eq(1L), any(), any())).thenReturn(List.of());
        when(leaseRepository.save(any(Lease.class))).thenAnswer(inv -> inv.getArgument(0));

        LeaseResponse response = service().create(new CreateLeaseRequest(
                1L, null, null, null, null, List.of(7L)));

        ArgumentCaptor<Lease> savedLease = ArgumentCaptor.forClass(Lease.class);
        verify(leaseRepository).save(savedLease.capture());
        Lease lease = savedLease.getValue();
        assertThat(lease.getRentAmount()).isEqualByComparingTo("1800.00");
        assertThat(lease.getSecurityDeposit()).isEqualByComparingTo("1800.00");
        assertThat(lease.getStartDate()).isEqualTo(LocalDate.now());
        assertThat(lease.getEndDate()).isNull();
        assertThat(lease.getTenants()).containsExactly(tenant);
        assertThat(unit.getStatus()).isEqualTo(UnitStatus.OCCUPIED);

        ArgumentCaptor<Charge> charge = ArgumentCaptor.forClass(Charge.class);
        verify(chargeRepository).save(charge.capture());
        assertThat(charge.getValue().getDescription()).isEqualTo("Security deposit");
        assertThat(charge.getValue().getAmount()).isEqualByComparingTo("1800.00");
        assertThat(charge.getValue().getLease()).isSameAs(lease);

        assertThat(response.active()).isTrue();
        assertThat(response.rentAmount()).isEqualByComparingTo("1800.00");
        assertThat(response.securityDeposit()).isEqualByComparingTo("1800.00");
    }

    @Test
    void createWithExplicitRentAndDeposit() {
        Unit unit = vacantUnit();
        when(unitRepository.findById(1L)).thenReturn(Optional.of(unit));
        when(tenantRepository.findById(7L)).thenReturn(Optional.of(tenant(7L, "A", "a@x.com", null)));
        when(leaseRepository.findOverlapping(eq(1L), any(), any())).thenReturn(List.of());
        when(leaseRepository.save(any(Lease.class))).thenAnswer(inv -> inv.getArgument(0));

        service().create(new CreateLeaseRequest(
                1L, LocalDate.now().minusDays(14), LocalDate.now().plusMonths(6),
                new BigDecimal("2000.00"), new BigDecimal("500.00"), List.of(7L)));

        ArgumentCaptor<Lease> savedLease = ArgumentCaptor.forClass(Lease.class);
        verify(leaseRepository).save(savedLease.capture());
        assertThat(savedLease.getValue().getRentAmount()).isEqualByComparingTo("2000.00");
        assertThat(savedLease.getValue().getSecurityDeposit()).isEqualByComparingTo("500.00");
        verify(chargeRepository).save(any(Charge.class));
    }

    @Test
    void createWithZeroDepositWaivesTheCharge() {
        Unit unit = vacantUnit();
        when(unitRepository.findById(1L)).thenReturn(Optional.of(unit));
        when(tenantRepository.findById(7L)).thenReturn(Optional.of(tenant(7L, "A", "a@x.com", null)));
        when(leaseRepository.findOverlapping(eq(1L), any(), any())).thenReturn(List.of());
        when(leaseRepository.save(any(Lease.class))).thenAnswer(inv -> inv.getArgument(0));

        service().create(new CreateLeaseRequest(
                1L, null, null, null, BigDecimal.ZERO, List.of(7L)));

        ArgumentCaptor<Lease> savedLease = ArgumentCaptor.forClass(Lease.class);
        verify(leaseRepository).save(savedLease.capture());
        assertThat(savedLease.getValue().getSecurityDeposit()).isNull();
        assertThat(unit.getStatus()).isEqualTo(UnitStatus.OCCUPIED);
        verifyNoInteractions(chargeRepository);
    }

    @Test
    void futureDatedLeaseLeavesUnitVacant() {
        Unit unit = vacantUnit();
        when(unitRepository.findById(1L)).thenReturn(Optional.of(unit));
        when(tenantRepository.findById(7L)).thenReturn(Optional.of(tenant(7L, "A", "a@x.com", null)));
        when(leaseRepository.findOverlapping(eq(1L), any(), any())).thenReturn(List.of());
        when(leaseRepository.save(any(Lease.class))).thenAnswer(inv -> inv.getArgument(0));

        service().create(new CreateLeaseRequest(
                1L, LocalDate.now().plusDays(30), null, null, null, List.of(7L)));

        assertThat(unit.getStatus()).isEqualTo(UnitStatus.VACANT);
        verify(chargeRepository).save(any(Charge.class)); // deposit still raised at signing
    }

    @Test
    void fullyPastLeaseLeavesUnitVacant() {
        Unit unit = vacantUnit();
        when(unitRepository.findById(1L)).thenReturn(Optional.of(unit));
        when(tenantRepository.findById(7L)).thenReturn(Optional.of(tenant(7L, "A", "a@x.com", null)));
        when(leaseRepository.findOverlapping(eq(1L), any(), any())).thenReturn(List.of());
        when(leaseRepository.save(any(Lease.class))).thenAnswer(inv -> inv.getArgument(0));

        service().create(new CreateLeaseRequest(
                1L, LocalDate.now().minusYears(2), LocalDate.now().minusDays(1),
                null, null, List.of(7L)));

        assertThat(unit.getStatus()).isEqualTo(UnitStatus.VACANT);
    }

    @Test
    void createOnMaintenanceUnitConflicts() {
        Unit unit = unitIn(UnitStatus.MAINTENANCE);
        when(unitRepository.findById(1L)).thenReturn(Optional.of(unit));

        assertThatThrownBy(() -> service().create(new CreateLeaseRequest(
                1L, null, null, null, null, List.of(7L))))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("under maintenance");
        verifyNoInteractions(leaseRepository, tenantRepository, chargeRepository);
    }

    @Test
    void overlappingLeaseConflicts() {
        Unit unit = vacantUnit();
        when(unitRepository.findById(1L)).thenReturn(Optional.of(unit));
        when(leaseRepository.findOverlapping(eq(1L), any(), any()))
                .thenReturn(List.of(new Lease(unit, LocalDate.now().minusDays(10), null,
                        new BigDecimal("1800.00"))));

        assertThatThrownBy(() -> service().create(new CreateLeaseRequest(
                1L, null, null, null, null, List.of(7L))))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already has a lease overlapping");
        verifyNoInteractions(tenantRepository, chargeRepository);
    }

    @Test
    void endDateBeforeStartDateRejected() {
        Unit unit = vacantUnit();
        when(unitRepository.findById(1L)).thenReturn(Optional.of(unit));

        assertThatThrownBy(() -> service().create(new CreateLeaseRequest(
                1L, LocalDate.now(), LocalDate.now().minusDays(1),
                null, null, List.of(7L))))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("precedes startDate");
    }

    @Test
    void negativeDepositRejected() {
        Unit unit = vacantUnit();
        when(unitRepository.findById(1L)).thenReturn(Optional.of(unit));

        assertThatThrownBy(() -> service().create(new CreateLeaseRequest(
                1L, null, null, null, new BigDecimal("-100.00"), List.of(7L))))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("securityDeposit cannot be negative");
    }

    @Test
    void createWithUnknownUnitOrTenantNotFound() {
        when(unitRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service().create(new CreateLeaseRequest(
                99L, null, null, null, null, List.of(7L))))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Unit 99 not found");

        Unit unit = vacantUnit();
        when(unitRepository.findById(1L)).thenReturn(Optional.of(unit));
        when(leaseRepository.findOverlapping(eq(1L), any(), any())).thenReturn(List.of());
        when(tenantRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service().create(new CreateLeaseRequest(
                1L, null, null, null, null, List.of(99L))))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Tenant 99 not found");
    }

    @Test
    void terminateClosesLeaseAndFreesUnit() {
        Unit unit = unitIn(UnitStatus.OCCUPIED);
        Lease lease = new Lease(unit, LocalDate.now().minusMonths(3), null,
                new BigDecimal("1800.00"), new BigDecimal("1800.00"));
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(lease));

        LeaseResponse response = service().terminate(1L, new TerminateLeaseRequest(null));

        assertThat(lease.getEndDate()).isEqualTo(LocalDate.now());
        assertThat(unit.getStatus()).isEqualTo(UnitStatus.VACANT);
        assertThat(response.active()).isFalse();
    }

    @Test
    void terminateCanBackdateWithinTheTerm() {
        Unit unit = unitIn(UnitStatus.OCCUPIED);
        LocalDate start = LocalDate.now().minusMonths(3);
        Lease lease = new Lease(unit, start, null, new BigDecimal("1800.00"), null);
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(lease));

        service().terminate(1L, new TerminateLeaseRequest(LocalDate.now().minusDays(5)));

        assertThat(lease.getEndDate()).isEqualTo(LocalDate.now().minusDays(5));
        assertThat(unit.getStatus()).isEqualTo(UnitStatus.VACANT);
    }

    @Test
    void terminateBeforeLeaseStartRejected() {
        Unit unit = unitIn(UnitStatus.OCCUPIED);
        Lease lease = new Lease(unit, LocalDate.now().minusDays(1), null,
                new BigDecimal("1800.00"), null);
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(lease));

        assertThatThrownBy(() -> service().terminate(1L,
                new TerminateLeaseRequest(lease.getStartDate().minusDays(1))))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("precedes the lease start");
        assertThat(lease.getEndDate()).isNull(); // nothing changed
    }

    @Test
    void terminateAlreadyClosedLeaseConflicts() {
        Unit unit = vacantUnit();
        Lease lease = new Lease(unit, LocalDate.now().minusYears(1), LocalDate.now().minusDays(30),
                new BigDecimal("1800.00"), null);
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(lease));

        assertThatThrownBy(() -> service().terminate(1L, new TerminateLeaseRequest(null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("not active");
    }

    @Test
    void terminateUnknownLeaseNotFound() {
        when(leaseRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service().terminate(99L, new TerminateLeaseRequest(null)))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Lease 99 not found");
    }

    @Test
    void renewRollsOverRentTenantsAndCarriesDepositForward() {
        Unit unit = unitIn(UnitStatus.OCCUPIED);
        Tenant tenant = tenant(7L, "Jordan Reyes", "jordan@example.com", "555-0100");
        Lease current = new Lease(unit, LocalDate.now().minusMonths(12), null,
                new BigDecimal("1800.00"), new BigDecimal("1800.00"));
        current.getTenants().add(tenant);
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(current));
        when(tenantRepository.findById(tenant.getId())).thenReturn(Optional.of(tenant));
        when(leaseRepository.findOverlapping(eq(unit.getId()), any(), any())).thenReturn(List.of());
        when(leaseRepository.save(any(Lease.class))).thenAnswer(inv -> inv.getArgument(0));

        LocalDate successorStart = LocalDate.now().plusDays(1);
        LeaseResponse response = service().renew(1L, new RenewLeaseRequest(null, null, null, null));

        assertThat(current.getEndDate()).isEqualTo(successorStart.minusDays(1));
        ArgumentCaptor<Lease> saved = ArgumentCaptor.forClass(Lease.class);
        verify(leaseRepository).save(saved.capture());
        Lease successor = saved.getValue();
        assertThat(successor.getStartDate()).isEqualTo(successorStart);
        assertThat(successor.getEndDate()).isNull();
        assertThat(successor.getRentAmount()).isEqualByComparingTo("1800.00");
        // The deposit collected at signing still stands — the successor must
        // not read as deposit-free.
        assertThat(successor.getSecurityDeposit()).isEqualByComparingTo("1800.00");
        assertThat(successor.getTenants()).containsExactly(tenant);
        // Renewing never raises a new deposit charge.
        verifyNoInteractions(chargeRepository);
        assertThat(response.active()).isTrue();
    }

    @Test
    void renewOfWaivedDepositStaysWaived() {
        Unit unit = unitIn(UnitStatus.OCCUPIED);
        Tenant tenant = tenant(7L, "Jordan Reyes", "jordan@example.com", "555-0100");
        Lease current = new Lease(unit, LocalDate.now().minusMonths(12), null,
                new BigDecimal("1800.00"), null);
        current.getTenants().add(tenant);
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(current));
        when(tenantRepository.findById(tenant.getId())).thenReturn(Optional.of(tenant));
        when(leaseRepository.findOverlapping(eq(unit.getId()), any(), any())).thenReturn(List.of());
        when(leaseRepository.save(any(Lease.class))).thenAnswer(inv -> inv.getArgument(0));

        service().renew(1L, new RenewLeaseRequest(null, null, null, null));

        ArgumentCaptor<Lease> saved = ArgumentCaptor.forClass(Lease.class);
        verify(leaseRepository).save(saved.capture());
        assertThat(saved.getValue().getSecurityDeposit()).isNull();
    }

    @Test
    void renewHonoursExplicitRentAndTenantRoster() {
        Unit unit = unitIn(UnitStatus.OCCUPIED);
        Tenant one = tenant(8L, "Jordan Reyes", "jordan@example.com", "555-0100");
        Tenant two = tenant(9L, "Alex Kim", "alex@example.com", "555-0200");
        Lease current = new Lease(unit, LocalDate.now().minusMonths(12), null,
                new BigDecimal("1800.00"), new BigDecimal("1800.00"));
        current.getTenants().add(one);
        current.getTenants().add(two);
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(current));
        when(tenantRepository.findById(8L)).thenReturn(Optional.of(one));
        when(tenantRepository.findById(9L)).thenReturn(Optional.of(two));
        when(leaseRepository.findOverlapping(eq(unit.getId()), any(), any())).thenReturn(List.of());
        when(leaseRepository.save(any(Lease.class))).thenAnswer(inv -> inv.getArgument(0));

        service().renew(1L, new RenewLeaseRequest(null, null, new BigDecimal("2100.00"), List.of(9L, 8L)));

        ArgumentCaptor<Lease> saved = ArgumentCaptor.forClass(Lease.class);
        verify(leaseRepository).save(saved.capture());
        assertThat(saved.getValue().getRentAmount()).isEqualByComparingTo("2100.00");
        // getTenants() is a HashSet — membership, not order, is the contract.
        assertThat(saved.getValue().getTenants()).containsExactlyInAnyOrder(two, one);
    }

    @Test
    void renewStartingTooEarlyRejected() {
        Unit unit = unitIn(UnitStatus.OCCUPIED);
        Lease current = new Lease(unit, LocalDate.now().minusDays(10), null,
                new BigDecimal("1800.00"), null);
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(current));

        assertThatThrownBy(() -> service().renew(1L,
                new RenewLeaseRequest(current.getStartDate(), null, null, null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("before it began");
        assertThat(current.getEndDate()).isNull(); // current contract untouched
        verifyNoInteractions(tenantRepository, chargeRepository);
    }

    @Test
    void renewOntoOverlappingLeaseConflicts() {
        Unit unit = unitIn(UnitStatus.OCCUPIED);
        Tenant tenant = tenant(7L, "Jordan Reyes", "jordan@example.com", "555-0100");
        Lease current = new Lease(unit, LocalDate.now().minusMonths(12), null,
                new BigDecimal("1800.00"), null);
        current.getTenants().add(tenant);
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(current));
        when(leaseRepository.findOverlapping(eq(unit.getId()), any(), any()))
                .thenReturn(List.of(new Lease(unit, LocalDate.now().plusDays(1), null,
                        new BigDecimal("1700.00"))));

        assertThatThrownBy(() -> service().renew(1L, new RenewLeaseRequest(null, null, null, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("another lease overlapping");
        verifyNoInteractions(tenantRepository, chargeRepository);
    }

    @Test
    void renewClosedLeaseConflicts() {
        Unit unit = vacantUnit();
        Lease lease = new Lease(unit, LocalDate.now().minusYears(1), LocalDate.now().minusDays(30),
                new BigDecimal("1800.00"), null);
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(lease));

        assertThatThrownBy(() -> service().renew(1L, new RenewLeaseRequest(null, null, null, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("not active");
    }

    @Test
    void renewWithNoTenantsRejected() {
        Unit unit = unitIn(UnitStatus.OCCUPIED);
        Lease current = new Lease(unit, LocalDate.now().minusMonths(12), null,
                new BigDecimal("1800.00"), null);
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(current));

        assertThatThrownBy(() -> service().renew(1L, new RenewLeaseRequest(null, null, null, List.of())))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("at least one tenant");
    }

    @Test
    void renewUnknownLeaseNotFound() {
        when(leaseRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service().renew(99L, new RenewLeaseRequest(null, null, null, null)))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Lease 99 not found");
    }
}
