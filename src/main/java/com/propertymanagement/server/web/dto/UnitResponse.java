package com.propertymanagement.server.web.dto;

import com.propertymanagement.server.domain.Unit;
import java.math.BigDecimal;

/** A unit as returned by the units endpoints. */
public record UnitResponse(
        Long id,
        Long propertyId,
        String propertyName,
        String unitNumber,
        Integer bedrooms,
        BigDecimal bathrooms,
        BigDecimal monthlyRent,
        String status) {

    public static UnitResponse from(Unit unit) {
        return new UnitResponse(
                unit.getId(),
                unit.getProperty().getId(),
                unit.getProperty().getName(),
                unit.getUnitNumber(),
                unit.getBedrooms(),
                unit.getBathrooms(),
                unit.getMonthlyRent(),
                unit.getStatus().name());
    }
}
