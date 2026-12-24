package com.propertymanagement.server.web.dto;

import com.propertymanagement.server.domain.Tenant;

/** A tenant as embedded in lease responses (and approval results). */
public record TenantResponse(Long id, String name, String email, String phone) {

    public static TenantResponse from(Tenant tenant) {
        return new TenantResponse(tenant.getId(), tenant.getName(), tenant.getEmail(), tenant.getPhone());
    }
}
