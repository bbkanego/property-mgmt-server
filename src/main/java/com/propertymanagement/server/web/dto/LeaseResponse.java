package com.propertymanagement.server.web.dto;

import com.propertymanagement.server.domain.Lease;
import com.propertymanagement.server.domain.Tenant;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

/**
 * A lease contract as returned by the leases endpoints. active = endDate is
 * NULL (the unit's current contract); tenants are embedded so clients can
 * render the signing roster without a second call.
 */
public record LeaseResponse(
        Long id,
        Long unitId,
        String propertyName,
        String unitNumber,
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal rentAmount,
        BigDecimal securityDeposit,
        boolean active,
        List<TenantResponse> tenants) {

    public static LeaseResponse from(Lease lease) {
        return new LeaseResponse(
                lease.getId(),
                lease.getUnit().getId(),
                lease.getUnit().getProperty().getName(),
                lease.getUnit().getUnitNumber(),
                lease.getStartDate(),
                lease.getEndDate(),
                lease.getRentAmount(),
                lease.getSecurityDeposit(),
                lease.isActive(),
                lease.getTenants().stream()
                        .sorted(Comparator.comparing(Tenant::getName))
                        .map(TenantResponse::from)
                        .toList());
    }
}
