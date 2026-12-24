package com.propertymanagement.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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
 * Payout semantics: the owner must co-own the property (property_owners
 * membership), paidOn defaults to today, the income period is optional but
 * never inverted, and lists answer newest paid-on date first — with ownerId
 * winning over propertyId when both filters are given.
 */
@ExtendWith(MockitoExtension.class)
class DisbursementServiceTest {

    @Mock
    OwnerDisbursementRepository disbursementRepository;

    @Mock
    OwnerRepository ownerRepository;

    @Mock
    PropertyRepository propertyRepository;

    private DisbursementService service() {
        return new DisbursementService(disbursementRepository, ownerRepository, propertyRepository);
    }

    private Owner carla() {
        return EntityIds.withId(new Owner("Carla Nguyen", "carla@example.com", "555-0300"), 1L);
    }

    private Property maple() {
        Property property = EntityIds.withId(
                new Property("Maple Court Apartments", "12 Maple Court", 24, "active"), 10L);
        property.getOwners().add(carla());
        return property;
    }

    private OwnerDisbursement payout(long id, LocalDate paidOn) {
        return EntityIds.withId(
                new OwnerDisbursement(carla(), maple(), new BigDecimal("800.00"), paidOn), id);
    }

    @Test
    void createDefaultsPaidOnToToday() {
        Owner owner = carla();
        Property property = maple();
        when(ownerRepository.findById(1L)).thenReturn(Optional.of(owner));
        when(propertyRepository.findById(10L)).thenReturn(Optional.of(property));
        when(disbursementRepository.save(any(OwnerDisbursement.class))).thenAnswer(inv -> inv.getArgument(0));

        DisbursementResponse response = service().create(new CreateDisbursementRequest(
                1L, 10L, new BigDecimal("800.00"), null, null, null, null));

        ArgumentCaptor<OwnerDisbursement> saved = ArgumentCaptor.forClass(OwnerDisbursement.class);
        verify(disbursementRepository).save(saved.capture());
        assertThat(saved.getValue().getPaidOn()).isEqualTo(LocalDate.now());
        assertThat(saved.getValue().getPeriodStart()).isNull();
        assertThat(saved.getValue().getPeriodEnd()).isNull();
        assertThat(response.ownerName()).isEqualTo("Carla Nguyen");
        assertThat(response.propertyName()).isEqualTo("Maple Court Apartments");
        assertThat(response.amount()).isEqualByComparingTo(new BigDecimal("800.00"));
    }

    @Test
    void createKeepsGivenPeriodPaidOnAndReference() {
        Owner owner = carla();
        Property property = maple();
        when(ownerRepository.findById(1L)).thenReturn(Optional.of(owner));
        when(propertyRepository.findById(10L)).thenReturn(Optional.of(property));
        when(disbursementRepository.save(any(OwnerDisbursement.class))).thenAnswer(inv -> inv.getArgument(0));

        DisbursementResponse response = service().create(new CreateDisbursementRequest(
                1L, 10L, new BigDecimal("1250.00"),
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30),
                LocalDate.of(2026, 12, 5), "CHK-1042"));

        assertThat(response.periodStart()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(response.periodEnd()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(response.paidOn()).isEqualTo(LocalDate.of(2026, 12, 5));
        assertThat(response.reference()).isEqualTo("CHK-1042");
    }

    @Test
    void ownerMustCoOwnTheProperty() {
        Owner owner = carla();
        Property strangerProperty = EntityIds.withId(
                new Property("Birch Lane House", "8 Birch Lane", 1, "active"), 11L);
        when(ownerRepository.findById(1L)).thenReturn(Optional.of(owner));
        when(propertyRepository.findById(11L)).thenReturn(Optional.of(strangerProperty));

        assertThatThrownBy(() -> service().create(new CreateDisbursementRequest(
                1L, 11L, new BigDecimal("800.00"), null, null, null, null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("Owner 1 does not own property 11");
        verifyNoInteractions(disbursementRepository);
    }

    @Test
    void invertedPeriodIsInvalidRequest() {
        Owner owner = carla();
        Property property = maple();
        when(ownerRepository.findById(1L)).thenReturn(Optional.of(owner));
        when(propertyRepository.findById(10L)).thenReturn(Optional.of(property));

        assertThatThrownBy(() -> service().create(new CreateDisbursementRequest(
                1L, 10L, new BigDecimal("800.00"),
                LocalDate.of(2026, 12, 31), LocalDate.of(2026, 11, 1), null, null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("precedes periodStart");
        verifyNoInteractions(disbursementRepository);
    }

    @Test
    void createWithUnknownOwnerIsNotFound() {
        when(ownerRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().create(new CreateDisbursementRequest(
                99L, 10L, new BigDecimal("800.00"), null, null, null, null)))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Owner 99 not found");
        verifyNoInteractions(disbursementRepository);
    }

    @Test
    void createWithUnknownPropertyIsNotFound() {
        Owner owner = carla();
        when(ownerRepository.findById(1L)).thenReturn(Optional.of(owner));
        when(propertyRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().create(new CreateDisbursementRequest(
                1L, 99L, new BigDecimal("800.00"), null, null, null, null)))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Property 99 not found");
        verifyNoInteractions(disbursementRepository);
    }

    @Test
    void findAllAnswersNewestPaidOnFirst() {
        OwnerDisbursement older = payout(1L, LocalDate.of(2026, 11, 5));
        OwnerDisbursement newer = payout(2L, LocalDate.of(2026, 12, 5));
        // Repository answer arrives oldest-first — the service pins the order.
        when(disbursementRepository.findAll()).thenReturn(List.of(older, newer));

        List<DisbursementResponse> responses = service().findAll(null, null);

        assertThat(responses).extracting(DisbursementResponse::id).containsExactly(2L, 1L);
    }

    @Test
    void findAllBreaksDateTiesWithIdDescending() {
        OwnerDisbursement first = payout(1L, LocalDate.of(2026, 12, 5));
        OwnerDisbursement second = payout(2L, LocalDate.of(2026, 12, 5));
        when(disbursementRepository.findAll()).thenReturn(List.of(first, second));

        List<DisbursementResponse> responses = service().findAll(null, null);

        assertThat(responses).extracting(DisbursementResponse::id).containsExactly(2L, 1L);
    }

    @Test
    void findAllWithOwnerIdWinsOverPropertyId() {
        OwnerDisbursement payout = payout(1L, LocalDate.of(2026, 12, 5));
        when(disbursementRepository.findByOwnerIdOrderByPaidOnDesc(1L)).thenReturn(List.of(payout));

        List<DisbursementResponse> responses = service().findAll(1L, 10L);

        assertThat(responses).hasSize(1);
        verify(disbursementRepository, never()).findByPropertyIdOrderByPaidOnDesc(10L);
        verify(disbursementRepository, never()).findAll();
    }

    @Test
    void findAllWithPropertyIdOnly() {
        OwnerDisbursement payout = payout(1L, LocalDate.of(2026, 12, 5));
        when(disbursementRepository.findByPropertyIdOrderByPaidOnDesc(10L)).thenReturn(List.of(payout));

        List<DisbursementResponse> responses = service().findAll(null, 10L);

        assertThat(responses).hasSize(1);
        verify(disbursementRepository, never()).findAll();
    }

    @Test
    void findUnknownDisbursementIsNotFound() {
        when(disbursementRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().find(99L))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Disbursement 99 not found");
    }
}
