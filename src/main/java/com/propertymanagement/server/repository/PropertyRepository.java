package com.propertymanagement.server.repository;

import com.propertymanagement.server.domain.Property;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for the properties table. */
public interface PropertyRepository extends JpaRepository<Property, Long> {

    /** Stable ordering so the dashboard table renders consistently. */
    List<Property> findAllByOrderByNameAsc();
}
