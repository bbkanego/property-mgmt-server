package com.propertymanagement.server.service;

import com.propertymanagement.server.domain.Owner;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.repository.OwnerRepository;
import com.propertymanagement.server.web.dto.CreateOwnerRequest;
import com.propertymanagement.server.web.dto.OwnerResponse;
import com.propertymanagement.server.web.dto.UpdateOwnerRequest;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owner registry for portfolio onboarding: owners are created first, then
 * referenced by property creation (CreatePropertyRequest.ownerIds).
 *
 * PATCH updates contact details in place — omitted (null) fields are left
 * unchanged, and a blank name is ignored (name cannot be cleared).
 */
@Service
@Transactional(readOnly = true)
public class OwnerService {

    private final OwnerRepository ownerRepository;

    public OwnerService(OwnerRepository ownerRepository) {
        this.ownerRepository = ownerRepository;
    }

    public List<OwnerResponse> findAll() {
        return ownerRepository.findAllByOrderByNameAsc().stream()
                .map(OwnerResponse::from)
                .toList();
    }

    public OwnerResponse find(Long id) {
        return OwnerResponse.from(requireOwner(id));
    }

    @Transactional
    public OwnerResponse create(CreateOwnerRequest request) {
        Owner owner = new Owner(request.name(), request.email(), request.phone());
        return OwnerResponse.from(ownerRepository.save(owner));
    }

    @Transactional
    public OwnerResponse update(Long id, UpdateOwnerRequest request) {
        Owner owner = requireOwner(id);
        if (request.name() != null && !request.name().isBlank()) {
            owner.setName(request.name());
        }
        if (request.email() != null) {
            owner.setEmail(request.email());
        }
        if (request.phone() != null) {
            owner.setPhone(request.phone());
        }
        return OwnerResponse.from(ownerRepository.save(owner));
    }

    private Owner requireOwner(Long id) {
        return ownerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Owner " + id + " not found."));
    }
}
