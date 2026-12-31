package com.propertymanagement.server.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.propertymanagement.server.domain.Application;
import com.propertymanagement.server.domain.ApplicationStatus;
import com.propertymanagement.server.domain.Property;
import com.propertymanagement.server.domain.Unit;
import com.propertymanagement.server.domain.UnitStatus;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

/** Slice test for ApplicationRepository (see OwnerRepositoryTest for rationale). */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
class ApplicationRepositoryTest {

    @Autowired
    ApplicationRepository applicationRepository;

    @Autowired
    UnitRepository unitRepository;

    @Autowired
    PropertyRepository propertyRepository;

    private Unit unit() {
        Property maple = propertyRepository.save(new Property("Maple Court Apartments", "12 Maple Court", 1, "active"));
        return unitRepository.save(new Unit(maple, "101", 2, new BigDecimal("1.0"),
                new BigDecimal("1500.00"), UnitStatus.VACANT));
    }

    @Test
    void findByUnitIdOrderByCreatedAtDescReturnsThePipelineForThatUnit() {
        Unit u = unit();
        applicationRepository.save(new Application(u, "Riley Chen"));
        applicationRepository.save(new Application(u, "Maria Gomez", ApplicationStatus.SCREENING));
        applicationRepository.save(new Application(u, "Sam Patel", ApplicationStatus.REJECTED));
        Unit u2 = unitRepository.save(new Unit(u.getProperty(), "102", 1, new BigDecimal("1.0"),
                new BigDecimal("1200.00"), UnitStatus.VACANT));
        applicationRepository.save(new Application(u2, "Dana Whitfield"));

        // Membership, not order: same-millisecond saves make createdAt ties possible.
        assertThat(applicationRepository.findByUnitIdOrderByCreatedAtDesc(u.getId())).hasSize(3);
        assertThat(applicationRepository.findByUnitIdOrderByCreatedAtDesc(u2.getId())).hasSize(1);
    }

    @Test
    void findByStatusReturnsTheScreeningQueue() {
        Unit u = unit();
        Unit u2 = unitRepository.save(new Unit(u.getProperty(), "102", 1, new BigDecimal("1.0"),
                new BigDecimal("1200.00"), UnitStatus.VACANT));

        applicationRepository.save(new Application(u, "Riley Chen"));
        applicationRepository.save(new Application(u, "Maria Gomez", ApplicationStatus.SCREENING));
        applicationRepository.save(new Application(u2, "Sam Patel", ApplicationStatus.SCREENING));
        applicationRepository.save(new Application(u, "Dana Whitfield", ApplicationStatus.APPROVED));

        assertThat(applicationRepository.findByStatus(ApplicationStatus.SCREENING)).hasSize(2);
        assertThat(applicationRepository.findByStatus(ApplicationStatus.APPROVED)).hasSize(1);
        assertThat(applicationRepository.findByStatus(ApplicationStatus.WITHDRAWN)).isEmpty();
    }

    @Test
    void findByStatusAndUnitIdNarrowsToTheQueueOfOneUnit() {
        Unit u = unit();
        Unit u2 = unitRepository.save(new Unit(u.getProperty(), "102", 1, new BigDecimal("1.0"),
                new BigDecimal("1200.00"), UnitStatus.VACANT));

        applicationRepository.save(new Application(u, "Riley Chen", ApplicationStatus.SCREENING));
        applicationRepository.save(new Application(u2, "Maria Gomez", ApplicationStatus.SCREENING));
        applicationRepository.save(new Application(u, "Sam Patel")); // SUBMITTED, not SCREENING

        assertThat(applicationRepository.findByStatusAndUnitId(ApplicationStatus.SCREENING, u.getId()))
                .extracting(Application::getApplicantName)
                .containsExactly("Riley Chen");
        assertThat(applicationRepository.findByStatusAndUnitId(ApplicationStatus.SCREENING, u2.getId()))
                .extracting(Application::getApplicantName)
                .containsExactly("Maria Gomez");
    }

    @Test
    void defaultsToSubmittedAndContactDetailsRoundTrip() {
        Unit u = unit();
        Application saved = applicationRepository.save(
                new Application(u, "Riley Chen")); // contact details collected during screening
        Application withContacts = applicationRepository.save(new Application(u, "Maria Gomez"));
        withContacts.setApplicantEmail("maria@example.com");
        withContacts.setApplicantPhone("555-0202");
        applicationRepository.save(withContacts);

        assertThat(applicationRepository.findById(saved.getId()).orElseThrow().getStatus())
                .isEqualTo(ApplicationStatus.SUBMITTED);
        Application reloaded = applicationRepository.findById(withContacts.getId()).orElseThrow();
        assertThat(reloaded.getApplicantEmail()).isEqualTo("maria@example.com");
        assertThat(reloaded.getApplicantPhone()).isEqualTo("555-0202");
    }
}
