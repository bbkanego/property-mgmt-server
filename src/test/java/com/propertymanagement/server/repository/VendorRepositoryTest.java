package com.propertymanagement.server.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.propertymanagement.server.domain.Vendor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

/** Slice test for VendorRepository (see OwnerRepositoryTest for rationale). */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
class VendorRepositoryTest {

    @Autowired
    VendorRepository vendorRepository;

    @Test
    void findAllByOrderByNameAscSortsVendorsByName() {
        vendorRepository.save(new Vendor("Zu Repair Co.", "zu@example.com", "555-0301"));
        vendorRepository.save(new Vendor("Acme Plumbing", null, null));

        assertThat(vendorRepository.findAllByOrderByNameAsc())
                .extracting(Vendor::getName)
                .containsExactly("Acme Plumbing", "Zu Repair Co.");
    }

    @Test
    void saveAssignsIdAndAuditTimestamps() {
        Vendor saved = vendorRepository.save(new Vendor("Northgate HVAC", "northgate@example.com", "555-0302"));

        assertThat(saved.getId()).isNotNull();
        assertThat(vendorRepository.findById(saved.getId())).isPresent();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
    }
}
