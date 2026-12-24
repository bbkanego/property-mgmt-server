package com.propertymanagement.server.web.dto;

import com.propertymanagement.server.domain.Owner;

/** An owner as returned by the owners endpoints. */
public record OwnerResponse(Long id, String name, String email, String phone) {

    public static OwnerResponse from(Owner owner) {
        return new OwnerResponse(owner.getId(), owner.getName(), owner.getEmail(), owner.getPhone());
    }
}
