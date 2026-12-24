package com.propertymanagement.server.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.propertymanagement.server.domain.ChargeFrequency;
import com.propertymanagement.server.domain.ChargeStatus;
import com.propertymanagement.server.exception.ConflictException;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.service.ChargeService;
import com.propertymanagement.server.web.dto.ChargeResponse;
import com.propertymanagement.server.web.dto.CreateChargeRequest;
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
 * The accounts-receivable surface over HTTP. Dates and enum fields are
 * asserted through the request captor (no JSR-310 JSON round-trip
 * surprises), the /overdue literal path is pinned against the /{id}
 * variable mapping, and the 409/404/405/400 paths pin the shared error
 * contract.
 */
@ExtendWith(MockitoExtension.class)
class ChargeControllerTest {

    @Mock
    ChargeService chargeService;

    private MockMvc mockMvc() {
        return MockMvcBuilders
                .standaloneSetup(new ChargeController(chargeService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private ChargeResponse rentCharge() {
        return new ChargeResponse(1L, 10L, "Maple Court Apartments", "101",
                "Rent — December", new BigDecimal("1800.00"), LocalDate.of(2026, 12, 1),
                ChargeStatus.OPEN, ChargeFrequency.ONE_TIME, false);
    }

    @Test
    void createMaterialisesRecurringCharges() throws Exception {
        when(chargeService.create(any())).thenReturn(List.of(rentCharge(), rentCharge()));

        mockMvc().perform(post("/api/charges")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"leaseId\":10,\"description\":\"Rent\","
                                + "\"amount\":1800,\"dueDate\":\"2027-01-01\","
                                + "\"frequency\":\"MONTHLY\",\"occurrences\":2}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].description").value("Rent — December"))
                .andExpect(jsonPath("$[1].status").value("OPEN"));

        ArgumentCaptor<CreateChargeRequest> captor =
                ArgumentCaptor.forClass(CreateChargeRequest.class);
        verify(chargeService).create(captor.capture());
        assertThat(captor.getValue().leaseId()).isEqualTo(10L);
        assertThat(captor.getValue().amount()).isEqualByComparingTo("1800.00");
        assertThat(captor.getValue().dueDate()).isEqualTo(LocalDate.of(2027, 1, 1));
        assertThat(captor.getValue().frequency()).isEqualTo(ChargeFrequency.MONTHLY);
        assertThat(captor.getValue().occurrences()).isEqualTo(2);
    }

    @Test
    void negativeAmountIsInvalidRequest() throws Exception {
        mockMvc().perform(post("/api/charges")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"leaseId\":10,\"description\":\"Rent\","
                                + "\"amount\":-5,\"dueDate\":\"2027-01-01\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void listReturnsAllCharges() throws Exception {
        when(chargeService.findAll(null)).thenReturn(List.of(rentCharge()));

        mockMvc().perform(get("/api/charges"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].unitNumber").value("101"))
                .andExpect(jsonPath("$[0].status").value("OPEN"))
                .andExpect(jsonPath("$[0].overdue").value(false));
    }

    @Test
    void listNarrowsToLeaseLedger() throws Exception {
        when(chargeService.findAll(10L)).thenReturn(List.of(rentCharge()));

        mockMvc().perform(get("/api/charges").param("leaseId", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        verify(chargeService).findAll(10L);
    }

    @Test
    void overdueScanReturnsPastDueCharges() throws Exception {
        ChargeResponse overdue = new ChargeResponse(2L, 10L, "Maple Court Apartments", "101",
                "Rent — November", new BigDecimal("1800.00"), LocalDate.of(2026, 11, 1),
                ChargeStatus.OPEN, ChargeFrequency.ONE_TIME, true);
        when(chargeService.findOverdue()).thenReturn(List.of(overdue));

        // The literal /overdue must win over the /{id} variable mapping.
        mockMvc().perform(get("/api/charges/overdue"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].overdue").value(true))
                .andExpect(jsonPath("$[0].description").value("Rent — November"));
    }

    @Test
    void findReturnsSingleCharge() throws Exception {
        when(chargeService.find(1L)).thenReturn(rentCharge());

        mockMvc().perform(get("/api/charges/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.propertyName").value("Maple Court Apartments"));
    }

    @Test
    void voidFlipsChargeToVoid() throws Exception {
        ChargeResponse voided = new ChargeResponse(1L, 10L, "Maple Court Apartments", "101",
                "Late fee — November", new BigDecimal("75.00"), LocalDate.of(2026, 11, 1),
                ChargeStatus.VOID, ChargeFrequency.ONE_TIME, false);
        when(chargeService.voidCharge(1L)).thenReturn(voided);

        mockMvc().perform(patch("/api/charges/1/void"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VOID"));
    }

    @Test
    void voidSettledChargeIs409() throws Exception {
        when(chargeService.voidCharge(1L)).thenThrow(new ConflictException(
                "Charge 1 is PAID; only OPEN charges can be voided."));

        mockMvc().perform(patch("/api/charges/1/void"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("conflict"))
                .andExpect(jsonPath("$.message").value(
                        containsString("only OPEN charges can be voided")));
    }

    @Test
    void missingChargeIs404() throws Exception {
        when(chargeService.find(99L)).thenThrow(new NotFoundException("Charge 99 not found."));

        mockMvc().perform(get("/api/charges/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("not_found"))
                .andExpect(jsonPath("$.message").value("Charge 99 not found."));
    }

    @Test
    void wrongHttpMethodIs405() throws Exception {
        // DELETE has no mapping on /api/charges/{id}; the catch-all must not
        // swallow Spring's method-not-supported signal into internal_error.
        mockMvc().perform(delete("/api/charges/1"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error").value("method_not_allowed"));
    }

    @Test
    void nonNumericIdIsInvalidRequest() throws Exception {
        // A path variable that cannot bind to Long is a client error, not a
        // server fault — the catch-all internal_error handler must not see it.
        mockMvc().perform(get("/api/charges/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"))
                .andExpect(jsonPath("$.message").value(
                        containsString("parameter 'id'")));
    }
}
