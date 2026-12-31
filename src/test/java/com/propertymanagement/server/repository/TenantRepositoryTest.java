package com.propertymanagement.server.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.propertymanagement.server.domain.Tenant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

/** Slice test for TenantRepository (see OwnerRepositoryTest for rationale). */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
class TenantRepositoryTest {

    @Autowired
    TenantRepository tenantRepository;

    @Test
    void findAllByOrderByNameAscSortsTenantsByName() {
        tenantRepository.save(new Tenant("Riley Chen", "riley@example.com", "555-0201"));
        tenantRepository.save(new Tenant("Maria Gomez", null, null));

        assertThat(tenantRepository.findAllByOrderByNameAsc())
                .extracting(Tenant::getName)
                .containsExactly("Maria Gomez", "Riley Chen");
    }

    @Test
    void saveAssignsIdAndAuditTimestamps() {
        Tenant saved = tenantRepository.save(new Tenant("Jonah Patel", "jonah@example.com", "555-0202"));

        assertThat(saved.getId()).isNotNull();
        assertThat(tenantRepository.findById(saved.getId())).isPresent();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
    }
}
