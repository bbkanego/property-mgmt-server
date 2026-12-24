package com.propertymanagement.server.repository;

import com.propertymanagement.server.domain.Payment;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for the payments table. */
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    /** Money received under one lease contract, newest payment first. */
    List<Payment> findByLeaseIdOrderByPaidOnDesc(Long leaseId);

    /** Payments recorded against a specific charge (settlement history),
     * via the payment_charges join table — one payment may settle several. */
    List<Payment> findByCharges_Id(Long chargeId);

    /** Payments received within a reporting window (inclusive). */
    List<Payment> findByPaidOnBetween(LocalDate from, LocalDate to);
}
