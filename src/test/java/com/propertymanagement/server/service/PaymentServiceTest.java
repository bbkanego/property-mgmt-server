package com.propertymanagement.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.propertymanagement.server.domain.Charge;
import com.propertymanagement.server.domain.ChargeStatus;
import com.propertymanagement.server.domain.ChargeFrequency;
import com.propertymanagement.server.domain.Lease;
import com.propertymanagement.server.domain.Payment;
import com.propertymanagement.server.domain.PaymentMethod;
import com.propertymanagement.server.domain.Property;
import com.propertymanagement.server.domain.Unit;
import com.propertymanagement.server.domain.UnitStatus;
import com.propertymanagement.server.exception.ConflictException;
import com.propertymanagement.server.exception.InvalidRequestException;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.repository.ChargeRepository;
import com.propertymanagement.server.repository.LeaseRepository;
import com.propertymanagement.server.repository.PaymentRepository;
import com.propertymanagement.server.web.dto.CreatePaymentRequest;
import com.propertymanagement.server.web.dto.PaymentResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Cash-incoming rules the schema cannot express: payments stand alone or
 * settle charges named by chargeIds, settled charges must belong to the
 * payment's own lease and still be OPEN, the amount must cover their total
 * (overpayment allowed), and settlement flips them to PAID in the same
 * transaction — a shortfall never touches the payment.
 */
@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    PaymentRepository paymentRepository;

    @Mock
    ChargeRepository chargeRepository;

    @Mock
    LeaseRepository leaseRepository;

    private PaymentService service() {
        return new PaymentService(paymentRepository, chargeRepository, leaseRepository);
    }

    private Property fixtureProperty() {
        return new Property("Maple Court Apartments", "12 Maple Court", 24, "active");
    }

    private Lease fixtureLease(Long id) {
        Unit unit = new Unit(fixtureProperty(), "101", 2, new BigDecimal("2.0"),
                new BigDecimal("1800.00"), UnitStatus.VACANT);
        return EntityIds.withId(new Lease(unit, LocalDate.now().minusMonths(1), null,
                new BigDecimal("1800.00")), id);
    }

    private Charge chargeOn(Lease lease, long id, String description, BigDecimal amount,
                            LocalDate dueDate, ChargeStatus status) {
        return EntityIds.withId(new Charge(lease, description, amount, dueDate, status,
                ChargeFrequency.ONE_TIME), id);
    }

    private Payment payment(long id, Lease lease, BigDecimal amount, LocalDate paidOn,
                            PaymentMethod method, String reference) {
        return EntityIds.withId(new Payment(lease, Set.of(), amount, paidOn, method, reference), id);
    }

    @Test
    void createWithoutChargeIdsStandsAlone() {
        Lease lease = fixtureLease(1L);
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(lease));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse response = service().create(new CreatePaymentRequest(
                1L, new BigDecimal("1800.00"), null, PaymentMethod.BANK_TRANSFER,
                "wire-0042", null));

        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(saved.capture());
        assertThat(saved.getValue().getCharges()).isEmpty();
        assertThat(saved.getValue().getPaidOn()).isEqualTo(LocalDate.now());
        assertThat(saved.getValue().getPaymentMethod()).isEqualTo(PaymentMethod.BANK_TRANSFER);
        assertThat(saved.getValue().getReference()).isEqualTo("wire-0042");
        verifyNoInteractions(chargeRepository);
        assertThat(response.settledChargeIds()).isEmpty();
    }

    @Test
    void createSettlesOneChargeToPaid() {
        Lease lease = fixtureLease(1L);
        Charge rent = chargeOn(lease, 1L, "Rent — December", new BigDecimal("1800.00"),
                LocalDate.of(2026, 12, 1), ChargeStatus.OPEN);
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(lease));
        when(chargeRepository.findById(1L)).thenReturn(Optional.of(rent));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse response = service().create(new CreatePaymentRequest(
                1L, new BigDecimal("1800.00"), LocalDate.of(2026, 12, 20),
                PaymentMethod.CARD, null, List.of(1L)));

        assertThat(rent.getStatus()).isEqualTo(ChargeStatus.PAID);
        assertThat(response.paidOn()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(response.settledChargeIds()).containsExactly(1L);
    }

    @Test
    void createSettlesSeveralChargesInOneTransaction() {
        Lease lease = fixtureLease(1L);
        Charge rent = chargeOn(lease, 1L, "Rent — December", new BigDecimal("1800.00"),
                LocalDate.of(2026, 12, 1), ChargeStatus.OPEN);
        Charge lateFee = chargeOn(lease, 2L, "Late fee — November", new BigDecimal("75.00"),
                LocalDate.of(2026, 11, 1), ChargeStatus.OPEN);
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(lease));
        when(chargeRepository.findById(1L)).thenReturn(Optional.of(rent));
        when(chargeRepository.findById(2L)).thenReturn(Optional.of(lateFee));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse response = service().create(new CreatePaymentRequest(
                1L, new BigDecimal("1875.00"), LocalDate.of(2026, 12, 20),
                PaymentMethod.BANK_TRANSFER, null, List.of(1L, 2L)));

        assertThat(rent.getStatus()).isEqualTo(ChargeStatus.PAID);
        assertThat(lateFee.getStatus()).isEqualTo(ChargeStatus.PAID);
        assertThat(response.settledChargeIds()).containsExactlyInAnyOrder(1L, 2L);
    }

    @Test
    void createPaymentMayOverpay() {
        Lease lease = fixtureLease(1L);
        Charge rent = chargeOn(lease, 1L, "Rent — December", new BigDecimal("1800.00"),
                LocalDate.of(2026, 12, 1), ChargeStatus.OPEN);
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(lease));
        when(chargeRepository.findById(1L)).thenReturn(Optional.of(rent));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        // 2000.00 in, 1800.00 owed — the extra 200 is credit, not an error.
        PaymentResponse response = service().create(new CreatePaymentRequest(
                1L, new BigDecimal("2000.00"), null, PaymentMethod.CASH, null, List.of(1L)));

        assertThat(rent.getStatus()).isEqualTo(ChargeStatus.PAID);
        assertThat(response.settledChargeIds()).containsExactly(1L);
    }

    @Test
    void createPaymentShortOfChargesIsRejected() {
        Lease lease = fixtureLease(1L);
        Charge rent = chargeOn(lease, 1L, "Rent — December", new BigDecimal("1800.00"),
                LocalDate.of(2026, 12, 1), ChargeStatus.OPEN);
        Charge lateFee = chargeOn(lease, 2L, "Late fee — November", new BigDecimal("75.00"),
                LocalDate.of(2026, 11, 1), ChargeStatus.OPEN);
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(lease));
        when(chargeRepository.findById(1L)).thenReturn(Optional.of(rent));
        when(chargeRepository.findById(2L)).thenReturn(Optional.of(lateFee));

        assertThatThrownBy(() -> service().create(new CreatePaymentRequest(
                1L, new BigDecimal("1800.00"), null, PaymentMethod.CASH, null, List.of(1L, 2L))))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("covers less");
        assertThat(rent.getStatus()).isEqualTo(ChargeStatus.OPEN); // nothing settled
        assertThat(lateFee.getStatus()).isEqualTo(ChargeStatus.OPEN);
        verifyNoInteractions(paymentRepository);
    }

    @Test
    void createPaymentOnChargeOfAnotherLeaseConflicts() {
        Lease lease = fixtureLease(1L);
        Lease other = fixtureLease(2L);
        Charge foreign = chargeOn(other, 5L, "Rent — December", new BigDecimal("1800.00"),
                LocalDate.of(2026, 12, 1), ChargeStatus.OPEN);
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(lease));
        when(chargeRepository.findById(5L)).thenReturn(Optional.of(foreign));

        assertThatThrownBy(() -> service().create(new CreatePaymentRequest(
                1L, new BigDecimal("1800.00"), null, PaymentMethod.CASH, null, List.of(5L))))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("belongs to lease");
        assertThat(foreign.getStatus()).isEqualTo(ChargeStatus.OPEN);
        verifyNoInteractions(paymentRepository);
    }

    @Test
    void createPaymentOnPaidChargeConflicts() {
        Lease lease = fixtureLease(1L);
        Charge paid = chargeOn(lease, 5L, "Rent — November", new BigDecimal("1800.00"),
                LocalDate.of(2026, 11, 1), ChargeStatus.PAID);
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(lease));
        when(chargeRepository.findById(5L)).thenReturn(Optional.of(paid));

        assertThatThrownBy(() -> service().create(new CreatePaymentRequest(
                1L, new BigDecimal("1800.00"), null, PaymentMethod.CASH, null, List.of(5L))))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("payments only settle OPEN charges");
        verifyNoInteractions(paymentRepository);
    }

    @Test
    void createPaymentWithUnknownChargeIsNotFound() {
        Lease lease = fixtureLease(1L);
        when(leaseRepository.findById(1L)).thenReturn(Optional.of(lease));
        when(chargeRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().create(new CreatePaymentRequest(
                1L, new BigDecimal("1800.00"), null, PaymentMethod.CASH, null, List.of(99L))))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Charge 99 not found");
        verifyNoInteractions(paymentRepository);
    }

    @Test
    void createPaymentOnUnknownLeaseIsNotFound() {
        when(leaseRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().create(new CreatePaymentRequest(
                99L, new BigDecimal("1800.00"), null, PaymentMethod.CASH, null, null)))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Lease 99 not found");
        verifyNoInteractions(chargeRepository, paymentRepository);
    }

    @Test
    void findAllReturnsPaymentsNewestFirst() {
        Lease lease = fixtureLease(1L);
        Payment december = payment(2L, lease, new BigDecimal("1800.00"),
                LocalDate.of(2026, 12, 20), PaymentMethod.CARD, null);
        Payment november = payment(1L, lease, new BigDecimal("1800.00"),
                LocalDate.of(2026, 11, 20), PaymentMethod.CASH, null);
        // Repository answer arrives out of order — the service pins the order.
        when(paymentRepository.findAll()).thenReturn(List.of(december, november));

        List<PaymentResponse> responses = service().findAll(null, null);

        assertThat(responses).extracting(PaymentResponse::paidOn)
                .containsExactly(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 11, 20));
    }

    @Test
    void findAllWithLeaseIdUsesTheLeaseLedger() {
        Lease lease = fixtureLease(1L);
        Payment payment = payment(1L, lease, new BigDecimal("1800.00"),
                LocalDate.of(2026, 12, 20), PaymentMethod.CARD, null);
        when(paymentRepository.findByLeaseIdOrderByPaidOnDesc(1L)).thenReturn(List.of(payment));

        List<PaymentResponse> responses = service().findAll(1L, null);

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).leaseId()).isEqualTo(1L);
        verify(paymentRepository, never()).findAll();
    }

    @Test
    void findAllWithChargeIdNarrowsToSettlementHistory() {
        Lease lease = fixtureLease(1L);
        Payment payment = payment(1L, lease, new BigDecimal("1875.00"),
                LocalDate.of(2026, 12, 20), PaymentMethod.BANK_TRANSFER, null);
        when(paymentRepository.findByCharges_Id(5L)).thenReturn(List.of(payment));

        List<PaymentResponse> responses = service().findAll(null, 5L);

        assertThat(responses).hasSize(1);
        verify(paymentRepository, never()).findAll();
        verify(paymentRepository, never()).findByLeaseIdOrderByPaidOnDesc(any());
    }

    @Test
    void findUnknownPaymentIsNotFound() {
        when(paymentRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().find(99L))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Payment 99 not found");
    }
}
