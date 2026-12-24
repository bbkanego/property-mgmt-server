package com.propertymanagement.server.repository;

import com.propertymanagement.server.domain.Owner;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for the owners table. */
public interface OwnerRepository extends JpaRepository<Owner, Long> {

    /** Stable ordering so owner pickers render consistently. */
    List<Owner> findAllByOrderByNameAsc();
}
