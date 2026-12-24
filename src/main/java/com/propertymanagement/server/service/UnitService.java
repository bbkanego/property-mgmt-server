package com.propertymanagement.server.service;

import com.propertymanagement.server.domain.Property;
import com.propertymanagement.server.domain.Unit;
import com.propertymanagement.server.domain.UnitStatus;
import com.propertymanagement.server.exception.ConflictException;
import com.propertymanagement.server.exception.InvalidRequestException;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.repository.ApplicationRepository;
import com.propertymanagement.server.repository.LeaseRepository;
import com.propertymanagement.server.repository.PropertyRepository;
import com.propertymanagement.server.repository.UnitRepository;
import com.propertymanagement.server.repository.WorkOrderRepository;
import com.propertymanagement.server.web.dto.CreateUnitRequest;
import com.propertymanagement.server.web.dto.UnitResponse;
import com.propertymanagement.server.web.dto.UnitsResponse;
import com.propertymanagement.server.web.dto.UpdateUnitStatusRequest;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Unit management under an existing property: list the property's units,
 * add another one, flip occupancy status, and delete a unit.
 *
 * The denormalized properties.units column is a summary of how many Unit
 * rows exist — it is recomputed from UnitRepository.countByPropertyId()
 * whenever units are created or removed, so it never drifts.
 *
 * Occupancy is lease-driven (see Lease.isActive()): a unit may only be
 * marked VACANT when no active lease covers it, OCCUPIED is never set by
 * hand (signing a lease occupies the unit), and MAINTENANCE is always
 * allowed. Deleting a unit is guarded by its referents — lease history,
 * applications and work orders all carry unit_id foreign keys — so a unit
 * with any history must be retired some other way.
 */
@Service
@Transactional(readOnly = true)
public class UnitService {

    private final UnitRepository unitRepository;
    private final PropertyRepository propertyRepository;
    private final LeaseRepository leaseRepository;
    private final ApplicationRepository applicationRepository;
    private final WorkOrderRepository workOrderRepository;

    public UnitService(UnitRepository unitRepository,
                       PropertyRepository propertyRepository,
                       LeaseRepository leaseRepository,
                       ApplicationRepository applicationRepository,
                       WorkOrderRepository workOrderRepository) {
        this.unitRepository = unitRepository;
        this.propertyRepository = propertyRepository;
        this.leaseRepository = leaseRepository;
        this.applicationRepository = applicationRepository;
        this.workOrderRepository = workOrderRepository;
    }

    public UnitsResponse findByProperty(Long propertyId) {
        requireProperty(propertyId);
        List<UnitResponse> units = unitRepository.findByPropertyIdOrderByUnitNumberAsc(propertyId).stream()
                .map(UnitResponse::from)
                .toList();
        return new UnitsResponse(units);
    }

    @Transactional
    public UnitResponse create(Long propertyId, CreateUnitRequest request) {
        Property property = requireProperty(propertyId);
        if (request.propertyId() != null && !request.propertyId().equals(propertyId)) {
            throw new InvalidRequestException(
                    "Body propertyId " + request.propertyId() + " does not match the property in the path.");
        }
        if (unitRepository.existsByPropertyIdAndUnitNumber(propertyId, request.unitNumber())) {
            throw new ConflictException(
                    "Unit " + request.unitNumber() + " already exists in property " + propertyId + ".");
        }
        UnitStatus status = request.status() == null
                ? UnitStatus.VACANT
                : parseStatus(request.status());
        Unit saved = unitRepository.save(new Unit(
                property,
                request.unitNumber(),
                request.bedrooms() == null ? 0 : request.bedrooms(),
                request.bathrooms(),
                request.monthlyRent(),
                status));
        property.setUnits(Math.toIntExact(unitRepository.countByPropertyId(propertyId)));
        return UnitResponse.from(saved);
    }

    @Transactional
    public UnitResponse updateStatus(Long unitId, UpdateUnitStatusRequest request) {
        Unit unit = unitRepository.findById(unitId)
                .orElseThrow(() -> new NotFoundException("Unit " + unitId + " not found."));
        UnitStatus status = parseStatus(request.status());
        switch (status) {
            case VACANT -> {
                if (leaseRepository.findByUnitIdAndEndDateIsNull(unitId).isPresent()) {
                    throw new ConflictException(
                            "Unit " + unitId + " still has an active lease; terminate it before vacating.");
                }
            }
            case OCCUPIED -> throw new ConflictException(
                    "Unit occupancy is lease-driven; sign a lease to occupy unit " + unitId + ".");
            case MAINTENANCE -> {
                // Always allowed — flagging repairs/turnover work never conflicts.
            }
        }
        unit.setStatus(status);
        return UnitResponse.from(unit);
    }

    /**
     * Removes a unit once its referents are gone: lease history, rental
     * applications and work orders all point at the unit (foreign keys),
     * so any of those blocks deletion. The property's denormalized unit
     * count is recomputed afterwards.
     */
    @Transactional
    public void delete(Long unitId) {
        Unit unit = unitRepository.findById(unitId)
                .orElseThrow(() -> new NotFoundException("Unit " + unitId + " not found."));
        if (!leaseRepository.findByUnitIdOrderByStartDateDesc(unitId).isEmpty()) {
            throw new ConflictException(
                    "Unit " + unitId + " has lease history and cannot be deleted.");
        }
        if (!applicationRepository.findByUnitIdOrderByCreatedAtDesc(unitId).isEmpty()) {
            throw new ConflictException(
                    "Unit " + unitId + " has applications on file and cannot be deleted.");
        }
        if (!workOrderRepository.findByUnitId(unitId).isEmpty()) {
            throw new ConflictException(
                    "Unit " + unitId + " has work orders and cannot be deleted.");
        }
        Long propertyId = unit.getProperty().getId();
        unitRepository.delete(unit);
        unitRepository.flush();
        Property property = requireProperty(propertyId);
        property.setUnits(Math.toIntExact(unitRepository.countByPropertyId(propertyId)));
    }

    private Property requireProperty(Long propertyId) {
        return propertyRepository.findById(propertyId)
                .orElseThrow(() -> new NotFoundException("Property " + propertyId + " not found."));
    }

    private UnitStatus parseStatus(String status) {
        try {
            return UnitStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException(
                    "Unit status must be one of VACANT, OCCUPIED, MAINTENANCE.");
        }
    }
}
