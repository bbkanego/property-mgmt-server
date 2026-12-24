package com.propertymanagement.server.web.dto;

import java.util.List;

/**
 * A property plus its co-owners, as returned by POST/PATCH/GET
 * /api/properties. The dashboard list (PropertyController) keeps using the
 * slimmer PropertiesResponse envelope.
 */
public record PropertyDetailResponse(
        Long id,
        String name,
        String address,
        Integer units,
        String status,
        List<OwnerResponse> owners) {
}
