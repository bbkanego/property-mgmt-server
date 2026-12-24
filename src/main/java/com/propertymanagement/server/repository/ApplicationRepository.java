package com.propertymanagement.server.repository;

import com.propertymanagement.server.domain.Application;
import com.propertymanagement.server.domain.ApplicationStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for the applications table. */
public interface ApplicationRepository extends JpaRepository<Application, Long> {

    /** Application pipeline for one unit, newest first. */
    List<Application> findByUnitIdOrderByCreatedAtDesc(Long unitId);

    /** Applications in a given screening state (the screening queue). */
    List<Application> findByStatus(ApplicationStatus status);

    /** One unit's applications in a given screening state. */
    List<Application> findByStatusAndUnitId(ApplicationStatus status, Long unitId);
}
