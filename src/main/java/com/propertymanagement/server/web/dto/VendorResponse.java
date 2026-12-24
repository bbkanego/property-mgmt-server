package com.propertymanagement.server.web.dto;

import com.propertymanagement.server.domain.Vendor;

/** A vendor as returned by the vendors endpoints. */
public record VendorResponse(Long id, String name, String email, String phone) {

    public static VendorResponse from(Vendor vendor) {
        return new VendorResponse(vendor.getId(), vendor.getName(), vendor.getEmail(), vendor.getPhone());
    }
}
