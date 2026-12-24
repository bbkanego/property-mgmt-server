package com.propertymanagement.server.service;

import com.propertymanagement.server.domain.Charge;
import com.propertymanagement.server.domain.ChargeStatus;
import com.propertymanagement.server.domain.Lease;
import com.propertymanagement.server.domain.Payment;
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
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cash received against lease contracts and how it settles charges.
 *
 * Rules enforced here (the schema only enforces column constraints):
 *   - Payments are recorded against an existing lease; a lease that has
 *     ended can still receive payments (late rent for a closed contract).
 *   - A payment may stand alone (an advance not yet tied to any charge
 *     row) or settle charges named by chargeIds. Settled charges must
 *     belong to the payment's own lease and still be OPEN; settlement is
 *     atomic — the charges flip to PAID in the same transaction.
 *   - The payment amount must cover the total of the charges it settles;
 *     overpayment is allowed (credit toward the next charge), a shortfall
 *     is rejected.
 */
@Service
@Transactional(readOnly = true)
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final ChargeRepository chargeRepository;
    private final LeaseRepository leaseRepository;

    public PaymentService(PaymentRepository paymentRepository,
                          ChargeRepository chargeRepository,
                          LeaseRepository leaseRepository) {
        this.paymentRepository = paymentRepository;
        this.chargeRepository = chargeRepository;
        this.leaseRepository = leaseRepository;
    }

    /** Money received, newest payment first; optionally narrowed to one
     * lease or to the settlement history of one charge. */
    @Transactional(readOnly = true)
    public List<PaymentResponse> findAll(Long leaseId, Long chargeId) {
        List<Payment> payments;
        if (chargeId != null) {
            payments = paymentRepository.findByCharges_Id(chargeId);
        } else if (leaseId != null) {
            payments = paymentRepository.findByLeaseIdOrderByPaidOnDesc(leaseId);
        } else {
            payments = paymentRepository.findAll();
        }
        return payments.stream()
                .sorted(Comparator.comparing(Payment::getPaidOn)
                        .thenComparing(Payment::getId)
                        .reversed())
                .map(PaymentResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PaymentResponse find(Long id) {
        return PaymentResponse.from(requirePayment(id));
    }

    /**
     * Records money received under a lease. paidOn defaults to today. When
     * chargeIds are named, every charge must belong to this lease and be
     * OPEN, the amount must cover their total, and each settles to PAID in
     * this transaction; a payment without chargeIds stands alone.
     */
    @Transactional
    public PaymentResponse create(CreatePaymentRequest request) {
        Lease lease = requireLease(request.leaseId());
        LocalDate paidOn = request.paidOn() == null ? LocalDate.now() : request.paidOn();
        Set<Long> chargeIds = request.chargeIds() == null
                ? Set.of()
                : Set.copyOf(request.chargeIds());
        List<Charge> settled = chargeIds.stream()
                .map(chargeId -> requireOpenChargeOnLease(chargeId, lease))
                .toList();
        BigDecimal owed = settled.stream()
                .map(Charge::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (request.amount().compareTo(owed) < 0) {
            throw new InvalidRequestException(
                    "Payment amount " + request.amount()
                    + " covers less than the charges it settles (" + owed + ").");
        }
        Payment payment = new Payment(lease, new HashSet<>(settled), request.amount(), paidOn,
                request.paymentMethod(), request.reference());
        settled.forEach(charge -> charge.setStatus(ChargeStatus.PAID));
        return PaymentResponse.from(paymentRepository.save(payment));
    }

    private Payment requirePayment(Long id) {
        return paymentRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Payment " + id + " not found."));
    }

    private Lease requireLease(Long id) {
        return leaseRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Lease " + id + " not found."));
    }

    private Charge requireOpenChargeOnLease(Long chargeId, Lease lease) {
        Charge charge = chargeRepository.findById(chargeId)
                .orElseThrow(() -> new NotFoundException("Charge " + chargeId + " not found."));
        if (!charge.getLease().getId().equals(lease.getId())) {
            throw new ConflictException(
                    "Charge " + chargeId + " belongs to lease " + charge.getLease().getId()
                    + ", not lease " + lease.getId() + " this payment is recorded under.");
        }
        if (charge.getStatus() != ChargeStatus.OPEN) {
            throw new ConflictException(
                    "Charge " + chargeId + " is " + charge.getStatus()
                    + "; payments only settle OPEN charges.");
        }
        return charge;
    }
}
