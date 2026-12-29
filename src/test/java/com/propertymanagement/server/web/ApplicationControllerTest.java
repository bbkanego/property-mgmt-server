package com.propertymanagement.server.web;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.SerializationFeature;
import com.propertymanagement.server.exception.ConflictException;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.security.JwtAuthenticationFilter;
import com.propertymanagement.server.security.JwtClaims;
import com.propertymanagement.server.service.ApplicationService;
import com.propertymanagement.server.web.dto.ApplicationApprovalResponse;
import com.propertymanagement.server.web.dto.ApplicationResponse;
import com.propertymanagement.server.web.dto.LeaseResponse;
import com.propertymanagement.server.web.dto.TenantResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * The applications pipeline over HTTP: filing, screening, and the
 * approve step that materialises Tenant + Lease. The approval payload
 * nests all three rows, so the contract test pins the nesting shape the
 * client renders in one pass.
 */
@ExtendWith(MockitoExtension.class)
class ApplicationControllerTest {

    @Mock
    ApplicationService applicationService;

    private MockMvc mockMvc() {
        // Dates must go on the wire as ISO-8601 strings, exactly like the
        // running app; WRITE_DATES_AS_TIMESTAMPS is disabled explicitly
        // because the default builder would otherwise serialize LocalDate
        // as [year, month, day].
        return MockMvcBuilders
                .standaloneSetup(new ApplicationController(applicationService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(
                        Jackson2ObjectMapperBuilder.json()
                                .featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                                .build()))
                .build();
    }

    private ApplicationResponse submitted() {
        return new ApplicationResponse(1L, 10L, "101", "Jordan Reyes",
                "jordan@example.com", "555-0100",
                LocalDate.of(2027, 1, 15), 2, 1, 1,
                "Acme Logistics", new BigDecimal("72000.00"),
                "Priya Reyes", "sister", "555-0111",
                "SUBMITTED");
    }

    private JwtClaims claims() {
        return new JwtClaims("2", "manager", null, "read", "MANAGER",
                Instant.now(), Instant.now().plusSeconds(300));
    }

    @Test
    void createFilesApplication() throws Exception {
        when(applicationService.create(any(), any())).thenReturn(submitted());

        mockMvc().perform(post("/api/applications")
                        .requestAttr(JwtAuthenticationFilter.CLAIMS_ATTRIBUTE, claims())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitId\":10,\"applicantName\":\"Jordan Reyes\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.unitId").value(10))
                .andExpect(jsonPath("$.unitNumber").value("101"))
                .andExpect(jsonPath("$.applicantName").value("Jordan Reyes"))
                .andExpect(jsonPath("$.status").value("SUBMITTED"));
    }

    @Test
    void blankApplicantNameIsInvalidRequest() throws Exception {
        mockMvc().perform(post("/api/applications")
                        .requestAttr(JwtAuthenticationFilter.CLAIMS_ATTRIBUTE, claims())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitId\":10,\"applicantName\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void listReturnsAllApplications() throws Exception {
        when(applicationService.findAll(any())).thenReturn(List.of(submitted()));

        mockMvc().perform(get("/api/applications")
                        .requestAttr(JwtAuthenticationFilter.CLAIMS_ATTRIBUTE, claims()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].applicantName").value("Jordan Reyes"))
                .andExpect(jsonPath("$[0].status").value("SUBMITTED"));
    }

    @Test
    void findReturnsSingleApplication() throws Exception {
        when(applicationService.find(eq(1L), any())).thenReturn(submitted());

        mockMvc().perform(get("/api/applications/1")
                        .requestAttr(JwtAuthenticationFilter.CLAIMS_ATTRIBUTE, claims()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                // Intake fields ride along on the wire: ISO date, counts, income.
                .andExpect(jsonPath("$.desiredMoveInDate").value("2027-01-15"))
                .andExpect(jsonPath("$.householdAdults").value(2))
                .andExpect(jsonPath("$.householdChildren").value(1))
                .andExpect(jsonPath("$.householdPets").value(1))
                .andExpect(jsonPath("$.employer").value("Acme Logistics"))
                .andExpect(jsonPath("$.annualIncome").value(72000.00))
                .andExpect(jsonPath("$.emergencyContactName").value("Priya Reyes"))
                .andExpect(jsonPath("$.emergencyContactRelationship").value("sister"))
                .andExpect(jsonPath("$.emergencyContactPhone").value("555-0111"));
    }

    @Test
    void updateMovesPipelineStatus() throws Exception {
        when(applicationService.update(eq(1L), any()))
                .thenReturn(new ApplicationResponse(1L, 10L, "101", "Jordan Reyes",
                        "jordan@example.com", "555-0100",
                        null, null, null, null, null, null, null, null, null,
                        "SCREENING"));

        mockMvc().perform(patch("/api/applications/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SCREENING\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SCREENING"));
    }

    @Test
    void approveReturnsApplicationTenantAndLease() throws Exception {
        TenantResponse tenant = new TenantResponse(2L, "Jordan Reyes",
                "jordan@example.com", "555-0100");
        LeaseResponse lease = new LeaseResponse(3L, 10L, "Maple Court Apartments",
                "101", LocalDate.of(2026, 1, 1), null,
                new BigDecimal("1800.00"), new BigDecimal("1800.00"), true,
                List.of(tenant));
        when(applicationService.approve(1L)).thenReturn(new ApplicationApprovalResponse(
                new ApplicationResponse(1L, 10L, "101", "Jordan Reyes",
                        "jordan@example.com", "555-0100",
                        null, null, null, null, null, null, null, null, null,
                        "APPROVED"),
                tenant, lease));

        mockMvc().perform(patch("/api/applications/1/approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.application.status").value("APPROVED"))
                .andExpect(jsonPath("$.tenant.name").value("Jordan Reyes"))
                .andExpect(jsonPath("$.lease.unitNumber").value("101"))
                .andExpect(jsonPath("$.lease.active").value(true))
                .andExpect(jsonPath("$.lease.tenants[0].email").value("jordan@example.com"));
    }

    @Test
    void maintenanceUnitConflictIs409() throws Exception {
        when(applicationService.create(any(), any()))
                .thenThrow(new ConflictException(
                        "Unit 10 (Maple Court Apartments 101) is under maintenance; clear it before approving."));

        mockMvc().perform(post("/api/applications")
                        .requestAttr(JwtAuthenticationFilter.CLAIMS_ATTRIBUTE, claims())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitId\":10,\"applicantName\":\"Jordan Reyes\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("conflict"))
                .andExpect(jsonPath("$.message").value(
                        containsString("maintenance")));
    }

    @Test
    void missingApplicationIs404() throws Exception {
        when(applicationService.find(eq(99L), any())).thenThrow(new NotFoundException("Application 99 not found."));

        mockMvc().perform(get("/api/applications/99")
                        .requestAttr(JwtAuthenticationFilter.CLAIMS_ATTRIBUTE, claims()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("not_found"))
                .andExpect(jsonPath("$.message").value("Application 99 not found."));
    }
}
