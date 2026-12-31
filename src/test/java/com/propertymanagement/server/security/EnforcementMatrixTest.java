package com.propertymanagement.server.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.propertymanagement.server.domain.Application;
import com.propertymanagement.server.domain.ApplicationStatus;
import com.propertymanagement.server.domain.Property;
import com.propertymanagement.server.domain.Role;
import com.propertymanagement.server.domain.Unit;
import com.propertymanagement.server.domain.UnitStatus;
import com.propertymanagement.server.domain.User;
import com.propertymanagement.server.repository.ApplicationRepository;
import com.propertymanagement.server.repository.PropertyRepository;
import com.propertymanagement.server.repository.UnitRepository;
import com.propertymanagement.server.repository.UserRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

/**
 * The full role enforcement matrix, exercised end to end through the real
 * stack: JwtAuthenticationFilter (token -> SecurityContext + claims
 * attribute) -> @PreAuthorize on the controllers -> the services.
 *
 * Unlike the standalone-setup controller tests (which bypass method
 * security), this boots the whole application context on embedded H2
 * (schema created from the entities, ddl-auto=create-drop) and drives the
 * HTTP endpoints with MockMvc. The @SpringBootTest property overrides
 * replace the PostgreSQL datasource (whose DB_USER/DB_PASSWORD have no
 * defaults) so the context can start without a database server.
 *
 * The matrix under test:
 *
 *   writes on non-application entities (properties, units, ...) — ADMIN/MANAGER
 *   POST /api/applications                                — ADMIN/MANAGER/APPLICANT
 *   PATCH /api/applications/{id}[/approve]                — ADMIN/MANAGER only
 *   GET  /api/applications                                — any authenticated
 *       (Applicant scoped to own filings; Viewer/Manager/Admin unscoped)
 *
 * Login (POST /api/auth/login) and health stay open; every other /api/**
 * path needs a bearer token (401 otherwise).
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:enforcement-matrix;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class EnforcementMatrixTest {

    /**
     * A valid POST /api/properties body. Bean validation runs BEFORE
     * @PreAuthorize (argument resolution precedes the method-security
     * proxy), so the role-denial tests below must send a body that would
     * otherwise be accepted — otherwise they would prove nothing but the
     * 400 validation path.
     */
    private static final String VALID_PROPERTY_BODY = """
            {"name":"Enforcement Test Court","address":"1 Test Street",
             "units":[{"unitNumber":"101","bedrooms":2,"bathrooms":2.0,
                       "monthlyRent":1500.00,"status":"VACANT"}],
             "status":"active"}""";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    JwtService jwtService;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    UserRepository userRepository;

    @Autowired
    PropertyRepository propertyRepository;

    @Autowired
    UnitRepository unitRepository;

    @Autowired
    ApplicationRepository applicationRepository;

    // ------------------------------------------------------------------
    // Applicant: may file applications (linked to the caller), may read
    // only its own filings; no write access to anything else.
    // ------------------------------------------------------------------

    @Test
    void applicantCanFileAnApplicationAndIsLinkedToTheCaller() throws Exception {
        User applicant = saveUser("applicant-file", Role.APPLICANT);
        Unit unit = vacantUnit("file");

        long applicationId = fileApplication(bearerFor(applicant), unit.getId(), "Jo Bloggs");

        Application stored = applicationRepository.findById(applicationId).orElseThrow();
        assertThat(stored.getStatus()).isEqualTo(ApplicationStatus.SUBMITTED);
        assertThat(stored.getApplicantUser()).isNotNull();
        assertThat(stored.getApplicantUser().getId()).isEqualTo(applicant.getId());
    }

    @Test
    void applicantCannotWriteToOtherEntities() throws Exception {
        User applicant = saveUser("applicant-write", Role.APPLICANT);

        long propertiesBefore = propertyRepository.count();
        mockMvc.perform(post("/api/properties")
                        .header("Authorization", bearerFor(applicant))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_PROPERTY_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("forbidden"));
        assertThat(propertyRepository.count()).isEqualTo(propertiesBefore);
    }

    @Test
    void applicantCannotReviewApplications() throws Exception {
        User manager = saveUser("manager-review", Role.MANAGER);
        User applicant = saveUser("applicant-review", Role.APPLICANT);
        Unit unit = vacantUnit("review");
        long applicationId = fileApplication(bearerFor(manager), unit.getId(), "Jo Bloggs");

        mockMvc.perform(patch("/api/applications/" + applicationId)
                        .header("Authorization", bearerFor(applicant))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("forbidden"));

        mockMvc.perform(patch("/api/applications/" + applicationId + "/approve")
                        .header("Authorization", bearerFor(applicant)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("forbidden"));

        // The denial happened before the service call: nothing moved.
        assertThat(applicationRepository.findById(applicationId).orElseThrow().getStatus())
                .isEqualTo(ApplicationStatus.SUBMITTED);
    }

    @Test
    void applicantReadsAreScopedToOwnFilings() throws Exception {
        User manager = saveUser("manager-reads", Role.MANAGER);
        User applicantA = saveUser("applicant-a", Role.APPLICANT);
        User applicantB = saveUser("applicant-b", Role.APPLICANT);
        User viewer = saveUser("viewer-reads", Role.VIEWER);
        Unit unit = vacantUnit("reads");

        long onBehalf = fileApplication(bearerFor(manager), unit.getId(), "Walk-in Prospect");
        long ownA = fileApplication(bearerFor(applicantA), unit.getId(), "Applicant A");
        long ownB = fileApplication(bearerFor(applicantB), unit.getId(), "Applicant B");

        // Each applicant sees exactly their own filing.
        assertThat(applicationIds(bearerFor(applicantA))).containsExactly(ownA);
        assertThat(applicationIds(bearerFor(applicantB))).containsExactly(ownB);

        // Staff and viewers see every filing, including applicants'.
        assertThat(applicationIds(bearerFor(manager))).contains(onBehalf, ownA, ownB);
        assertThat(applicationIds(bearerFor(viewer))).contains(onBehalf, ownA, ownB);

        // An applicant asking for someone else's filing (or an unlinked
        // on-behalf filing) gets 404, not 403 — no existence disclosure.
        mockMvc.perform(get("/api/applications/" + ownB)
                        .header("Authorization", bearerFor(applicantA)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("not_found"));
        mockMvc.perform(get("/api/applications/" + onBehalf)
                        .header("Authorization", bearerFor(applicantA)))
                .andExpect(status().isNotFound());

        // Its own filing stays visible.
        mockMvc.perform(get("/api/applications/" + ownA)
                        .header("Authorization", bearerFor(applicantA)))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------
    // Manager: full review powers over applications; on-behalf filings
    // stay unlinked (no user to link).
    // ------------------------------------------------------------------

    @Test
    void managerCanScreenAndApproveApplications() throws Exception {
        User manager = saveUser("manager-approve", Role.MANAGER);
        Unit unit = vacantUnit("approve");
        long applicationId = fileApplication(bearerFor(manager), unit.getId(), "Jo Bloggs");

        mockMvc.perform(patch("/api/applications/" + applicationId)
                        .header("Authorization", bearerFor(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SCREENING\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SCREENING"));

        mockMvc.perform(patch("/api/applications/" + applicationId + "/approve")
                        .header("Authorization", bearerFor(manager)))
                .andExpect(status().isOk());

        // Approval ran: the unit is now occupied by the new tenant.
        assertThat(unitRepository.findById(unit.getId()).orElseThrow().getStatus())
                .isEqualTo(UnitStatus.OCCUPIED);
    }

    @Test
    void managerFilingOnBehalfStaysUnlinked() throws Exception {
        User manager = saveUser("manager-onbehalf", Role.MANAGER);
        Unit unit = vacantUnit("onbehalf");

        long applicationId = fileApplication(bearerFor(manager), unit.getId(), "Walk-in Prospect");

        assertThat(applicationRepository.findById(applicationId).orElseThrow().getApplicantUser())
                .isNull();
    }

    // ------------------------------------------------------------------
    // Viewer: formal read-only role — every GET works, every write is
    // rejected with 403 forbidden.
    // ------------------------------------------------------------------

    @Test
    void viewerIsReadOnlyButSeesEverything() throws Exception {
        User viewer = saveUser("viewer-ro", Role.VIEWER);
        User manager = saveUser("manager-ro", Role.MANAGER);
        Unit unit = vacantUnit("viewer-ro");
        long applicationId = fileApplication(bearerFor(manager), unit.getId(), "Jo Bloggs");

        long propertiesBefore = propertyRepository.count();
        mockMvc.perform(post("/api/properties")
                        .header("Authorization", bearerFor(viewer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_PROPERTY_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("forbidden"));
        assertThat(propertyRepository.count()).isEqualTo(propertiesBefore);

        // Reads stay open to the viewer role.
        assertThat(applicationIds(bearerFor(viewer))).contains(applicationId);

        mockMvc.perform(get("/api/me")
                        .header("Authorization", bearerFor(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("VIEWER"))
                .andExpect(jsonPath("$.username").value("viewer-ro"))
                .andExpect(jsonPath("$.subject").value(String.valueOf(viewer.getId())));
    }

    // ------------------------------------------------------------------
    // Authentication boundary: the login endpoint and the 401 contract.
    // ------------------------------------------------------------------

    @Test
    void loginIssuesRoleBearingTokensAndRejectsBadCredentials() throws Exception {
        // The same BCrypt hash db/data.sql seeds for the applicant account
        // ("applicant-password"), so the login path is exercised against a
        // realistic users row.
        User applicant = userRepository.save(new User(
                "login-applicant", "applicant@propmax.example.com",
                "$2a$10$RRug8KoyO.kLZrhPjyHYOukbaj1wPAZxAo/mriF.olqz380oaVJwS",
                Role.APPLICANT));

        String loginResponse = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"login-applicant\",\"password\":\"applicant-password\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = objectMapper.readTree(loginResponse).get("accessToken").asText();

        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("APPLICANT"))
                .andExpect(jsonPath("$.username").value("login-applicant"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"login-applicant\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("invalid_credentials"));
    }

    @Test
    void missingOrInvalidTokenIsRejectedBeforeAnyHandlerRuns() throws Exception {
        mockMvc.perform(get("/api/applications"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("unauthorized"));

        mockMvc.perform(get("/api/applications").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("invalid_token"));

        // The public endpoints stay open.
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------
    // Fixtures
    // ------------------------------------------------------------------

    private User saveUser(String username, Role role) {
        return userRepository.save(new User(username, username + "@example.com",
                passwordEncoder.encode("password"), role));
    }

    /** Bearer header value for a token issued by the real JwtService. */
    private String bearerFor(User user) {
        return "Bearer " + jwtService.issueToken(user);
    }

    private Unit vacantUnit(String tag) {
        Property property = propertyRepository.save(
                new Property("Enforcement " + tag + " Court", "1 Test Street", 1, "active"));
        return unitRepository.save(new Unit(property, "101", 2, new BigDecimal("2.0"),
                new BigDecimal("1500.00"), UnitStatus.VACANT));
    }

    /** Files an application as the given caller and returns its id. */
    private long fileApplication(String authorization, long unitId, String applicantName)
            throws Exception {
        String body = """
                {"unitId":%d,"applicantName":"%s","applicantEmail":"%s","applicantPhone":"555-0100","desiredMoveInDate":"2027-01-15","ssn":"123-45-6789"}"""
                .formatted(unitId, applicantName,
                        applicantName.replace(" ", "").toLowerCase() + "@example.com");
        String responseBody = mockMvc.perform(post("/api/applications")
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(responseBody).get("id").asLong();
    }

    /** Ids returned by GET /api/applications for the given caller. */
    private List<Long> applicationIds(String authorization) throws Exception {
        String responseBody = mockMvc.perform(get("/api/applications")
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Long> ids = new ArrayList<>();
        for (var element : objectMapper.readTree(responseBody)) {
            ids.add(element.get("id").asLong());
        }
        return ids;
    }
}