package com.propertymanagement.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.propertymanagement.server.domain.Property;
import com.propertymanagement.server.domain.Unit;
import com.propertymanagement.server.domain.UnitStatus;
import com.propertymanagement.server.exception.ConflictException;
import com.propertymanagement.server.exception.InvalidRequestException;
import com.propertymanagement.server.repository.OwnerRepository;
import com.propertymanagement.server.repository.PropertyRepository;
import com.propertymanagement.server.repository.UnitRepository;
import com.propertymanagement.server.web.dto.CreatePropertyRequest;
import com.propertymanagement.server.web.dto.PropertyResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PropertyServiceTest {

    @Mock
    PropertyRepository propertyRepository;

    @Mock
    OwnerRepository ownerRepository;

    @Mock
    UnitRepository unitRepository;

    private PropertyService service() {
        return new PropertyService(propertyRepository, ownerRepository, unitRepository);
    }

    @Test
    void mapsEntitiesToResponseDtos() {
        Property maple = new Property("Maple Court Apartments", "12 Maple Court", 24, "active");
        Property cedar = new Property("Cedar Heights", "7 Cedar Avenue", 36, "maintenance");
        when(propertyRepository.findAllByOrderByNameAsc()).thenReturn(List.of(maple, cedar));

        List<PropertyResponse> properties = service().findAll();

        assertThat(properties).hasSize(2);
        assertThat(properties.get(0))
                .extracting(PropertyResponse::id, PropertyResponse::name, PropertyResponse::address,
                        PropertyResponse::units, PropertyResponse::status)
                .containsExactly(null, "Maple Court Apartments", "12 Maple Court", 24, "active");
        assertThat(properties.get(1).status()).isEqualTo("maintenance");
    }

    @Test
    void emptyTableYieldsEmptyList() {
        when(propertyRepository.findAllByOrderByNameAsc()).thenReturn(List.of());

        assertThat(service().findAll()).isEmpty();
    }

    @Test
    void createMaterializesInitialUnits() {
        when(propertyRepository.save(org.mockito.ArgumentMatchers.any(Property.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(unitRepository.save(org.mockito.ArgumentMatchers.any(Unit.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        var created = service().create(new CreatePropertyRequest(
                "Maple Court Apartments", "12 Maple Court",
                List.of(
                        new CreatePropertyRequest.InitialUnit(
                                "101", null, null, new BigDecimal("1800.00"), null),
                        new CreatePropertyRequest.InitialUnit(
                                "102", 2, new BigDecimal("2.0"), new BigDecimal("2100.00"), "MAINTENANCE")),
                null, null));

        assertThat(created.name()).isEqualTo("Maple Court Apartments");
        assertThat(created.status()).isEqualTo("active");
        assertThat(created.units()).isEqualTo(2);
        assertThat(created.owners()).isEmpty();

        ArgumentCaptor<Property> savedProperty = ArgumentCaptor.forClass(Property.class);
        ArgumentCaptor<Unit> savedUnits = ArgumentCaptor.forClass(Unit.class);
        org.mockito.Mockito.verify(propertyRepository).save(savedProperty.capture());
        org.mockito.Mockito.verify(unitRepository, org.mockito.Mockito.times(2)).save(savedUnits.capture());
        Unit studio = savedUnits.getAllValues().get(0);
        assertThat(studio.getUnitNumber()).isEqualTo("101");
        assertThat(studio.getBedrooms()).isZero();
        assertThat(studio.getStatus()).isEqualTo(UnitStatus.VACANT);
        assertThat(studio.getProperty()).isSameAs(savedProperty.getValue());
        Unit flagged = savedUnits.getAllValues().get(1);
        assertThat(flagged.getBedrooms()).isEqualTo(2);
        assertThat(flagged.getStatus()).isEqualTo(UnitStatus.MAINTENANCE);
    }

    @Test
    void createRejectsUnknownStatus() {
        assertThatThrownBy(() -> service().create(new CreatePropertyRequest(
                "Somewhere", "1 Nowhere Street",
                List.of(new CreatePropertyRequest.InitialUnit(
                        "1", null, null, new BigDecimal("1000.00"), null)),
                "renovating", null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("active, maintenance, inactive");
    }

    @Test
    void createRejectsDuplicateUnitNumbers() {
        assertThatThrownBy(() -> service().create(new CreatePropertyRequest(
                "Maple Court Apartments", "12 Maple Court",
                List.of(
                        new CreatePropertyRequest.InitialUnit(
                                "101", null, null, new BigDecimal("1800.00"), null),
                        new CreatePropertyRequest.InitialUnit(
                                "101", null, null, new BigDecimal("1800.00"), null)),
                null, null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("Duplicate unit number '101'");
    }

    @Test
    void deleteBlockedWhileUnitsExist() {
        Property maple = new Property("Maple Court Apartments", "12 Maple Court", 24, "active");
        when(propertyRepository.findById(1L)).thenReturn(Optional.of(maple));
        when(unitRepository.countByPropertyId(1L)).thenReturn(2L);

        assertThatThrownBy(() -> service().delete(1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("delete them first");
    }
}
