package com.propertymanagement.server.repository;

import com.propertymanagement.server.domain.Tenant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for the tenants table. */
public interface TenantRepository extends JpaRepository<Tenant, Long> {

    /** Stable ordering so tenant pickers render consistently. */
    List<Tenant> findAllByOrderByNameAsc();
}
