package com.propertymanagement.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.propertymanagement.server.domain.Vendor;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.repository.VendorRepository;
import com.propertymanagement.server.web.dto.CreateVendorRequest;
import com.propertymanagement.server.web.dto.UpdateVendorRequest;
import com.propertymanagement.server.web.dto.VendorResponse;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Vendor registry semantics: registration stores the contact details, list
 * answers come back in name order (the repository finder pins that), and
 * PATCH leaves omitted fields unchanged — a blank name is ignored because
 * name cannot be cleared.
 */
@ExtendWith(MockitoExtension.class)
class VendorServiceTest {

    @Mock
    VendorRepository vendorRepository;

    private VendorService service() {
        return new VendorService(vendorRepository);
    }

    private Vendor vendor(long id, String name, String email, String phone) {
        return EntityIds.withId(new Vendor(name, email, phone), id);
    }

    @Test
    void createStoresContactDetails() {
        when(vendorRepository.save(any(Vendor.class))).thenAnswer(inv -> inv.getArgument(0));

        VendorResponse response = service().create(
                new CreateVendorRequest("Ace Plumbing", "ace@example.com", "555-0200"));

        ArgumentCaptor<Vendor> saved = ArgumentCaptor.forClass(Vendor.class);
        verify(vendorRepository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("Ace Plumbing");
        assertThat(saved.getValue().getEmail()).isEqualTo("ace@example.com");
        assertThat(saved.getValue().getPhone()).isEqualTo("555-0200");
        assertThat(response.name()).isEqualTo("Ace Plumbing");
    }

    @Test
    void findAllAnswersInNameOrder() {
        Vendor ace = vendor(1L, "Ace Plumbing", null, null);
        Vendor bobby = vendor(2L, "Bobby's Paint", null, null);
        when(vendorRepository.findAllByOrderByNameAsc()).thenReturn(List.of(ace, bobby));

        List<VendorResponse> responses = service().findAll();

        assertThat(responses).extracting(VendorResponse::name)
                .containsExactly("Ace Plumbing", "Bobby's Paint");
    }

    @Test
    void updatePatchesOnlyProvidedFields() {
        Vendor ace = vendor(1L, "Ace Plumbing", "ace@example.com", "555-0200");
        when(vendorRepository.findById(1L)).thenReturn(Optional.of(ace));
        when(vendorRepository.save(ace)).thenReturn(ace);

        VendorResponse response = service().update(1L, new UpdateVendorRequest(null, null, "555-0999"));

        assertThat(ace.getName()).isEqualTo("Ace Plumbing"); // untouched
        assertThat(ace.getEmail()).isEqualTo("ace@example.com"); // untouched
        assertThat(ace.getPhone()).isEqualTo("555-0999");
        assertThat(response.phone()).isEqualTo("555-0999");
    }

    @Test
    void blankNameIsIgnored() {
        Vendor ace = vendor(1L, "Ace Plumbing", null, null);
        when(vendorRepository.findById(1L)).thenReturn(Optional.of(ace));
        when(vendorRepository.save(ace)).thenReturn(ace);

        service().update(1L, new UpdateVendorRequest("", null, null));

        assertThat(ace.getName()).isEqualTo("Ace Plumbing"); // cannot be cleared
    }

    @Test
    void findUnknownVendorIsNotFound() {
        when(vendorRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().find(99L))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Vendor 99 not found");
    }

    @Test
    void updateUnknownVendorIsNotFound() {
        when(vendorRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().update(99L, new UpdateVendorRequest("X", null, null)))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Vendor 99 not found");
    }
}
