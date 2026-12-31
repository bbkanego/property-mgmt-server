package com.propertymanagement.server.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.propertymanagement.server.domain.Owner;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

/**
 * Slice test for OwnerRepository: starts a real JPA context against an
 * in-memory H2 schema (create-drop) so derived query method names are
 * actually bound — compilation alone cannot catch a malformed finder.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
class OwnerRepositoryTest {

    @Autowired
    OwnerRepository ownerRepository;

    @Test
    void findAllByOrderByNameAscSortsOwnersByName() {
        ownerRepository.save(new Owner("Yolanda Reyes", null, null));
        ownerRepository.save(new Owner("Adeline Brooks", "adeline@example.com", "555-0100"));

        assertThat(ownerRepository.findAllByOrderByNameAsc())
                .extracting(Owner::getName)
                .containsExactly("Adeline Brooks", "Yolanda Reyes");
    }

    @Test
    void saveAssignsIdAndAuditTimestamps() {
        Owner saved = ownerRepository.save(new Owner("Maple Holdings LLC", "maple@example.com", "555-0101"));

        assertThat(saved.getId()).isNotNull();
        assertThat(ownerRepository.findById(saved.getId())).isPresent();
        // Audit columns come from the BaseEntity mapped superclass.
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
    }
}
