package com.propertymanagement.server.web.dto;

import java.util.List;

/**
 * Envelope for GET /api/properties/{id}/units, matching the dashboard's
 * envelope style (see PropertiesResponse).
 */
public record UnitsResponse(List<UnitResponse> units) {

    public static UnitsResponse of(List<UnitResponse> units) {
        return new UnitsResponse(units);
    }
}
