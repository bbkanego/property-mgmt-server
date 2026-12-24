package com.propertymanagement.server.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.propertymanagement.server.exception.ConflictException;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.service.LeaseService;
import com.propertymanagement.server.web.dto.LeaseResponse;
import com.propertymanagement.server.web.dto.RenewLeaseRequest;
import com.propertymanagement.server.web.dto.TenantResponse;
import com.propertymanagement.server.web.dto.TerminateLeaseRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * The lease contract over HTTP. terminate and renew take optional bodies,
 * so the controller synthesises the all-null defaults — the captor
 * assertions pin exactly what the service receives in that case, and the
 * 409/400 paths pin the shared error contract.
 */
@ExtendWith(MockitoExtension.class)
class LeaseControllerTest {

    @Mock
    LeaseService leaseService;

    private MockMvc mockMvc() {
        return MockMvcBuilders
                .standaloneSetup(new LeaseController(leaseService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private LeaseResponse signedLease() {
        return new LeaseResponse(1L, 10L, "Maple Court Apartments", "101",
                LocalDate.of(2026, 1, 1), null,
                new BigDecimal("1800.00"), new BigDecimal("1800.00"), true,
                List.of(new TenantResponse(7L, "Jordan Reyes",
                        "jordan@example.com", "555-0100")));
    }

    @Test
    void createSignsLeaseWithEmbeddedTenants() throws Exception {
        when(leaseService.create(any())).thenReturn(signedLease());

        mockMvc().perform(post("/api/leases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitId\":10,\"tenantIds\":[7]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.unitId").value(10))
                .andExpect(jsonPath("$.unitNumber").value("101"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.tenants.length()").value(1))
                .andExpect(jsonPath("$.tenants[0].name").value("Jordan Reyes"));
    }

    @Test
    void emptyTenantRosterIsInvalidRequest() throws Exception {
        mockMvc().perform(post("/api/leases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitId\":10,\"tenantIds\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void malformedJsonIsInvalidRequest() throws Exception {
        mockMvc().perform(post("/api/leases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitId\":10,"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void listReturnsAllLeases() throws Exception {
        when(leaseService.findAll()).thenReturn(List.of(signedLease()));

        mockMvc().perform(get("/api/leases"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].unitNumber").value("101"))
                .andExpect(jsonPath("$[0].active").value(true));
    }

    @Test
    void findReturnsSingleLease() throws Exception {
        when(leaseService.find(1L)).thenReturn(signedLease());

        mockMvc().perform(get("/api/leases/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.tenants[0].name").value("Jordan Reyes"));
    }

    @Test
    void terminateWithoutBodyDefaultsToToday() throws Exception {
        when(leaseService.terminate(eq(1L), any())).thenReturn(signedLease());

        mockMvc().perform(patch("/api/leases/1/terminate"))
                .andExpect(status().isOk());

        ArgumentCaptor<TerminateLeaseRequest> captor =
                ArgumentCaptor.forClass(TerminateLeaseRequest.class);
        verify(leaseService).terminate(eq(1L), captor.capture());
        assertThat(captor.getValue().endDate()).isNull();
    }

    @Test
    void terminateForwardsBackdatedEndDate() throws Exception {
        when(leaseService.terminate(eq(1L), any())).thenReturn(signedLease());

        mockMvc().perform(patch("/api/leases/1/terminate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endDate\":\"2026-12-01\"}"))
                .andExpect(status().isOk());

        ArgumentCaptor<TerminateLeaseRequest> captor =
                ArgumentCaptor.forClass(TerminateLeaseRequest.class);
        verify(leaseService).terminate(eq(1L), captor.capture());
        assertThat(captor.getValue().endDate()).isEqualTo(LocalDate.of(2026, 12, 1));
    }

    @Test
    void renewWithoutBodyReturnsSuccessorLease() throws Exception {
        when(leaseService.renew(eq(1L), any())).thenReturn(signedLease());

        mockMvc().perform(patch("/api/leases/1/renew"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.active").value(true));

        ArgumentCaptor<RenewLeaseRequest> captor =
                ArgumentCaptor.forClass(RenewLeaseRequest.class);
        verify(leaseService).renew(eq(1L), captor.capture());
        assertThat(captor.getValue()).isEqualTo(new RenewLeaseRequest(null, null, null, null));
    }

    @Test
    void renewWithRentOverrideForwardsIt() throws Exception {
        when(leaseService.renew(eq(1L), any())).thenReturn(signedLease());

        mockMvc().perform(patch("/api/leases/1/renew")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rentAmount\":2000}"))
                .andExpect(status().isCreated());

        ArgumentCaptor<RenewLeaseRequest> captor =
                ArgumentCaptor.forClass(RenewLeaseRequest.class);
        verify(leaseService).renew(eq(1L), captor.capture());
        assertThat(captor.getValue().rentAmount()).isEqualTo(new BigDecimal("2000"));
    }

    @Test
    void overlappingLeaseIs409() throws Exception {
        when(leaseService.create(any()))
                .thenThrow(new ConflictException(
                        "Unit 10 already has a lease overlapping that period."));

        mockMvc().perform(post("/api/leases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitId\":10,\"tenantIds\":[7]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("conflict"))
                .andExpect(jsonPath("$.message").value(
                        containsString("overlapping")));
    }

    @Test
    void missingLeaseIs404() throws Exception {
        when(leaseService.find(99L)).thenThrow(new NotFoundException("Lease 99 not found."));

        mockMvc().perform(get("/api/leases/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("not_found"))
                .andExpect(jsonPath("$.message").value("Lease 99 not found."));
    }

    @Test
    void wrongHttpMethodIs405() throws Exception {
        // DELETE has no mapping on /api/leases/{id}; the catch-all must not
        // swallow Spring's method-not-supported signal into internal_error.
        mockMvc().perform(delete("/api/leases/1"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error").value("method_not_allowed"));
    }

    @Test
    void nonNumericIdIsInvalidRequest() throws Exception {
        // A path variable that cannot bind to Long is a client error, not a
        // server fault — the catch-all internal_error handler must not see it.
        mockMvc().perform(get("/api/leases/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"))
                .andExpect(jsonPath("$.message").value(
                        containsString("parameter 'id'")));
    }
}
