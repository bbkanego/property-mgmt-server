package com.propertymanagement.server.repository;

import com.propertymanagement.server.domain.Vendor;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for the vendors table. */
public interface VendorRepository extends JpaRepository<Vendor, Long> {

    /** Stable ordering so vendor pickers render consistently. */
    List<Vendor> findAllByOrderByNameAsc();
}
