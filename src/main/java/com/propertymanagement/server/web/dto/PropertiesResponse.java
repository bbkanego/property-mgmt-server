package com.propertymanagement.server.web.dto;

import java.util.List;

/**
 * Response of GET /api/properties — wrapped in an envelope because the
 * Angular client reads response.properties.
 */
public record PropertiesResponse(List<PropertyResponse> properties) {
}
