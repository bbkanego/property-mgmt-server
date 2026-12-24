package com.propertymanagement.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.propertymanagement.server.domain.Charge;
import com.propertymanagement.server.domain.ChargeFrequency;
import com.propertymanagement.server.domain.ChargeStatus;
import com.propertymanagement.server.domain.Lease;
import com.propertymanagement.server.domain.Property;
import com.propertymanagement.server.domain.Unit;
import com.propertymanagement.server.domain.UnitStatus;
import com.propertymanagement.server.exception.ConflictException;
import com.propertymanagement.server.exception.InvalidRequestException;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.repository.ChargeRepository;
import com.propertymanagement.server.repository.LeaseRepository;
import com.propertymanagement.server.web.dto.ChargeResponse;
import com.propertymanagement.server.web.dto.CreateChargeRequest;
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
 * Accounts-receivable rules the schema cannot express: charges raise against
 * an existing lease, recurring charges materialize their occurrences up
 * front on the cadence (one row each, nothing scheduled in the background),
 * the overdue scan is OPEN-and-past-due, and voiding only waives charges
 * that are still OPEN.
 */
@ExtendWith(MockitoExtension.class)
class ChargeServiceTest {

    @Mock
    ChargeRepository chargeRepository;

    @Mock
    LeaseRepository leaseRepository;

    private ChargeService service() {
        return new ChargeService(chargeRepository, leaseRepository);
    }

    private Property fixtureProperty() {
        return new Property("Maple Court Apartments", "12 Maple Court", 24, "active");
    }

    private Lease fixtureLease() {
        Unit unit = new Unit(fixtureProperty(), "101", 2, new BigDecimal("2.0"),
                new BigDecimal("1800.00"), UnitStatus.VACANT);
        return EntityIds.withId(new Lease(unit, LocalDate.now().minusMonths(1), null,
                new BigDecimal("1800.00")), 1L);
    }

    private Charge chargeOn(Lease lease, long id, String description, BigDecimal amount,
                            LocalDate dueDate, ChargeStatus status) {
        return EntityIds.withId(new Charge(lease, description, amount, dueDate, status,
                ChargeFrequency.ONE_TIME), id);
    }

    @Test
    void createDefaultsToOneTimeOpenCharge() {
        Lease lease = fixtureLease();
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(lease));
        when(chargeRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        List<ChargeResponse> responses = service().create(new CreateChargeRequest(
                1L, "Rent — December", new BigDecimal("1800.00"),
                LocalDate.now().plusDays(10), null, null));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Charge>> saved = ArgumentCaptor.forClass(List.class);
        verify(chargeRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).hasSize(1);
        Charge charge = saved.getValue().get(0);
        assertThat(charge.getLease()).isSameAs(lease);
        assertThat(charge.getDescription()).isEqualTo("Rent — December");
        assertThat(charge.getAmount()).isEqualByComparingTo("1800.00");
        assertThat(charge.getDueDate()).isEqualTo(LocalDate.now().plusDays(10));
        assertThat(charge.getStatus()).isEqualTo(ChargeStatus.OPEN);
        assertThat(charge.getFrequency()).isEqualTo(ChargeFrequency.ONE_TIME);

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).status()).isEqualTo(ChargeStatus.OPEN);
        assertThat(responses.get(0).overdue()).isFalse();
        // property/unit labels ride along so AR screens need no second call
        assertThat(responses.get(0).propertyName()).isEqualTo("Maple Court Apartments");
        assertThat(responses.get(0).unitNumber()).isEqualTo("101");
    }

    @Test
    void createMonthlyMaterializesEachOccurrence() {
        Lease lease = fixtureLease();
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(lease));
        when(chargeRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        LocalDate first = LocalDate.of(2027, 1, 1);
        List<ChargeResponse> responses = service().create(new CreateChargeRequest(
                1L, "Rent", new BigDecimal("1800.00"), first,
                ChargeFrequency.MONTHLY, 3));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Charge>> saved = ArgumentCaptor.forClass(List.class);
        verify(chargeRepository).saveAll(saved.capture());
        List<Charge> charges = saved.getValue();
        assertThat(charges).hasSize(3);
        assertThat(charges).extracting(Charge::getDueDate)
                .containsExactly(first, first.plusMonths(1), first.plusMonths(2));
        assertThat(charges).allSatisfy(c -> {
            assertThat(c.getStatus()).isEqualTo(ChargeStatus.OPEN);
            assertThat(c.getFrequency()).isEqualTo(ChargeFrequency.MONTHLY);
        });
        assertThat(responses).hasSize(3);
    }

    @Test
    void createQuarterlyStepsThreeMonths() {
        Lease lease = fixtureLease();
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(lease));
        when(chargeRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        LocalDate first = LocalDate.of(2027, 1, 1);
        service().create(new CreateChargeRequest(
                1L, "Quarterly maintenance fee", new BigDecimal("90.00"), first,
                ChargeFrequency.QUARTERLY, 3));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Charge>> saved = ArgumentCaptor.forClass(List.class);
        verify(chargeRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(Charge::getDueDate)
                .containsExactly(first, first.plusMonths(3), first.plusMonths(6));
    }

    @Test
    void createAnnualStepsTwelveMonths() {
        Lease lease = fixtureLease();
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(lease));
        when(chargeRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        LocalDate first = LocalDate.of(2027, 1, 1);
        service().create(new CreateChargeRequest(
                1L, "Annual insurance premium", new BigDecimal("360.00"), first,
                ChargeFrequency.ANNUAL, 2));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Charge>> saved = ArgumentCaptor.forClass(List.class);
        verify(chargeRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(Charge::getDueDate)
                .containsExactly(first, first.plusMonths(12));
    }

    @Test
    void oneTimeWithMultipleOccurrencesIsRejected() {
        Lease lease = fixtureLease();
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(lease));

        assertThatThrownBy(() -> service().create(new CreateChargeRequest(
                1L, "Rent", new BigDecimal("1800.00"), LocalDate.now(), null, 3)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("occurrences must be 1");
        verifyNoInteractions(chargeRepository);
    }

    @Test
    void createOnUnknownLeaseIsNotFound() {
        when(leaseRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().create(new CreateChargeRequest(
                99L, "Rent", new BigDecimal("1800.00"), LocalDate.now(), null, null)))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Lease 99 not found");
        verifyNoInteractions(chargeRepository);
    }

    @Test
    void findAllWithoutFilterReturnsLedgerSortedByDueDate() {
        Lease lease = fixtureLease();
        Charge december = chargeOn(lease, 2L, "Rent — December", new BigDecimal("1800.00"),
                LocalDate.of(2026, 12, 1), ChargeStatus.OPEN);
        Charge november = chargeOn(lease, 1L, "Rent — November", new BigDecimal("1800.00"),
                LocalDate.of(2026, 11, 1), ChargeStatus.OPEN);
        // Repository answer arrives out of order — the service pins the order.
        when(chargeRepository.findAll()).thenReturn(List.of(december, november));

        List<ChargeResponse> responses = service().findAll(null);

        assertThat(responses).extracting(ChargeResponse::dueDate)
                .containsExactly(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1));
    }

    @Test
    void findAllWithLeaseIdUsesTheLeaseLedger() {
        Lease lease = fixtureLease();
        Charge charge = chargeOn(lease, 1L, "Rent — December", new BigDecimal("1800.00"),
                LocalDate.of(2026, 12, 1), ChargeStatus.OPEN);
        when(chargeRepository.findByLeaseIdOrderByDueDateAsc(1L)).thenReturn(List.of(charge));

        List<ChargeResponse> responses = service().findAll(1L);

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).leaseId()).isEqualTo(1L);
        verify(chargeRepository, never()).findAll();
    }

    @Test
    void findOverdueScansOpenChargesPastDue() {
        Lease lease = fixtureLease();
        Charge pastDue = chargeOn(lease, 1L, "Rent — November", new BigDecimal("1800.00"),
                LocalDate.now().minusDays(1), ChargeStatus.OPEN);
        when(chargeRepository.findByStatusAndDueDateBefore(ChargeStatus.OPEN, LocalDate.now()))
                .thenReturn(List.of(pastDue));

        List<ChargeResponse> responses = service().findOverdue();

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).overdue()).isTrue();
        verify(chargeRepository).findByStatusAndDueDateBefore(ChargeStatus.OPEN, LocalDate.now());
    }

    @Test
    void findUnknownChargeIsNotFound() {
        when(chargeRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().find(99L))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Charge 99 not found");
    }

    @Test
    void voidChargeFlipsOpenToVoid() {
        Lease lease = fixtureLease();
        Charge charge = chargeOn(lease, 5L, "Late fee — November", new BigDecimal("75.00"),
                LocalDate.now().minusDays(5), ChargeStatus.OPEN);
        when(chargeRepository.findById(5L)).thenReturn(Optional.of(charge));

        ChargeResponse response = service().voidCharge(5L);

        assertThat(charge.getStatus()).isEqualTo(ChargeStatus.VOID);
        assertThat(response.status()).isEqualTo(ChargeStatus.VOID);
    }

    @Test
    void paidAndVoidedChargesCannotBeVoided() {
        Lease lease = fixtureLease();
        Charge paid = chargeOn(lease, 5L, "Rent — November", new BigDecimal("1800.00"),
                LocalDate.now().minusMonths(1), ChargeStatus.PAID);
        Charge voided = chargeOn(lease, 6L, "Waived late fee", new BigDecimal("75.00"),
                LocalDate.now().minusMonths(1), ChargeStatus.VOID);
        when(chargeRepository.findById(5L)).thenReturn(Optional.of(paid));
        when(chargeRepository.findById(6L)).thenReturn(Optional.of(voided));

        assertThatThrownBy(() -> service().voidCharge(5L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("only OPEN charges can be voided");
        assertThatThrownBy(() -> service().voidCharge(6L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("only OPEN charges can be voided");
        assertThat(paid.getStatus()).isEqualTo(ChargeStatus.PAID); // untouched
    }
}
