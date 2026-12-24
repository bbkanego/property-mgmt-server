package com.propertymanagement.server.service;

import com.propertymanagement.server.domain.Owner;
import com.propertymanagement.server.domain.Property;
import com.propertymanagement.server.domain.Unit;
import com.propertymanagement.server.domain.UnitStatus;
import com.propertymanagement.server.exception.ConflictException;
import com.propertymanagement.server.exception.InvalidRequestException;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.repository.OwnerRepository;
import com.propertymanagement.server.repository.PropertyRepository;
import com.propertymanagement.server.repository.UnitRepository;
import com.propertymanagement.server.web.dto.CreatePropertyRequest;
import com.propertymanagement.server.web.dto.OwnerResponse;
import com.propertymanagement.server.web.dto.PropertyDetailResponse;
import com.propertymanagement.server.web.dto.PropertyResponse;
import com.propertymanagement.server.web.dto.UpdatePropertyRequest;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Property CRUD.
 *
 * Reads back the dashboard list (GET /api/properties, served by
 * PropertyController) and the single-property detail; writes back the
 * Portfolio & Asset Onboarding flow (POST/PATCH/DELETE /api/properties).
 *
 * Every property needs at least one unit to be rentable — create()
 * materializes the request's initial units in the same transaction and
 * seeds the denormalized units column with their count. UnitService keeps
 * the count in sync as units are added or removed afterwards.
 */
@Service
public class PropertyService {

    /** Mirrors the schema CHECK on properties.status. */
    private static final Set<String> ALLOWED_STATUS = Set.of("active", "maintenance", "inactive");

    private final PropertyRepository propertyRepository;
    private final OwnerRepository ownerRepository;
    private final UnitRepository unitRepository;

    public PropertyService(PropertyRepository propertyRepository,
                           OwnerRepository ownerRepository,
                           UnitRepository unitRepository) {
        this.propertyRepository = propertyRepository;
        this.ownerRepository = ownerRepository;
        this.unitRepository = unitRepository;
    }

    @Transactional(readOnly = true)
    public List<PropertyResponse> findAll() {
        return propertyRepository.findAllByOrderByNameAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PropertyDetailResponse find(Long id) {
        return toDetail(requireProperty(id));
    }

    /**
     * Onboards a property together with its initial units: every property
     * must have at least one unit (the request's units list is non-empty by
     * contract), and the Unit rows are materialized here in the same
     * transaction as the Property row, with the denormalized units column
     * seeded from their count. Unit defaults mirror CreateUnitRequest:
     * bedrooms 0 (studio), nullable bathrooms, status VACANT.
     */
    @Transactional
    public PropertyDetailResponse create(CreatePropertyRequest request) {
        requireDistinctUnitNumbers(request.units());
        Property property = new Property(
                request.name(),
                request.address(),
                request.units().size(),
                request.status() == null ? "active" : requireStatus(request.status()));
        for (Long ownerId : request.ownerIds() == null ? List.<Long>of() : request.ownerIds()) {
            property.getOwners().add(requireOwner(ownerId));
        }
        Property saved = propertyRepository.save(property);
        for (CreatePropertyRequest.InitialUnit unit : request.units()) {
            unitRepository.save(new Unit(
                    saved,
                    unit.unitNumber(),
                    unit.bedrooms() == null ? 0 : unit.bedrooms(),
                    unit.bathrooms(),
                    unit.monthlyRent(),
                    unit.status() == null ? UnitStatus.VACANT : UnitStatus.valueOf(unit.status())));
        }
        return toDetail(saved);
    }

    @Transactional
    public PropertyDetailResponse update(Long id, UpdatePropertyRequest request) {
        Property property = requireProperty(id);
        if (request.name() != null && !request.name().isBlank()) {
            property.setName(request.name());
        }
        if (request.address() != null && !request.address().isBlank()) {
            property.setAddress(request.address());
        }
        if (request.status() != null) {
            property.setStatus(requireStatus(request.status()));
        }
        if (request.ownerIds() != null) {
            property.getOwners().clear();
            for (Long ownerId : request.ownerIds()) {
                property.getOwners().add(requireOwner(ownerId));
            }
        }
        return toDetail(propertyRepository.save(property));
    }

    /**
     * A property may only be deleted once it is empty of units — leases,
     * charges and payments hang off units, so the unit rows must go first
     * (UnitService refuses to delete units that carry lease history).
     */
    @Transactional
    public void delete(Long id) {
        Property property = requireProperty(id);
        long unitCount = unitRepository.countByPropertyId(id);
        if (unitCount > 0) {
            throw new ConflictException(
                    "Property " + id + " still has " + unitCount + " unit(s); delete them first.");
        }
        property.getOwners().clear();
        propertyRepository.delete(property);
    }

    private Property requireProperty(Long id) {
        return propertyRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Property " + id + " not found"));
    }

    private Owner requireOwner(Long id) {
        return ownerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Owner " + id + " not found"));
    }

    private String requireStatus(String status) {
        if (!ALLOWED_STATUS.contains(status)) {
            throw new InvalidRequestException(
                    "Property status must be one of active, maintenance, inactive.");
        }
        return status;
    }

    /**
     * Unit numbers are unique per property (schema constraint
     * uq_units_property_number); a create request that repeats one within
     * its own units list is rejected before anything is persisted.
     */
    private void requireDistinctUnitNumbers(List<CreatePropertyRequest.InitialUnit> units) {
        Set<String> seen = new HashSet<>();
        for (CreatePropertyRequest.InitialUnit unit : units) {
            if (!seen.add(unit.unitNumber())) {
                throw new InvalidRequestException(
                        "Duplicate unit number '" + unit.unitNumber() + "' in the request.");
            }
        }
    }

    private PropertyResponse toResponse(Property property) {
        return new PropertyResponse(
                property.getId(),
                property.getName(),
                property.getAddress(),
                property.getUnits(),
                property.getStatus());
    }

    private PropertyDetailResponse toDetail(Property property) {
        List<OwnerResponse> owners = property.getOwners().stream()
                .sorted(Comparator.comparing(Owner::getName))
                .map(OwnerResponse::from)
                .toList();
        return new PropertyDetailResponse(
                property.getId(),
                property.getName(),
                property.getAddress(),
                property.getUnits(),
                property.getStatus(),
                owners);
    }
}
