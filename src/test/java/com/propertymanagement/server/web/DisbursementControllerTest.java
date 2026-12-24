package com.propertymanagement.server.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.service.DisbursementService;
import com.propertymanagement.server.web.dto.CreateDisbursementRequest;
import com.propertymanagement.server.web.dto.DisbursementResponse;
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
 * The payout surface over HTTP: POST is 201 with the request fields carried
 * through the captor (response-body dates are not asserted — see
 * ChargeControllerTest for the JSR-310 rationale), the ?ownerId= /
 * ?propertyId= filters pass through (precedence is service behavior), the
 * list rides the "disbursements" envelope, and the 400 (amount floor /
 * missing owner) / 404 / 405 paths pin the shared error contract.
 */
@ExtendWith(MockitoExtension.class)
class DisbursementControllerTest {

    @Mock
    DisbursementService disbursementService;

    private MockMvc mockMvc() {
        return MockMvcBuilders
                .standaloneSetup(new DisbursementController(disbursementService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private DisbursementResponse novemberPayout() {
        return new DisbursementResponse(1L, 1L, "Carla Nguyen", 10L, "Maple Court Apartments",
                new BigDecimal("1250.00"), LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30),
                LocalDate.of(2026, 12, 5), "CHK-1042");
    }

    @Test
    void createIsCreated() throws Exception {
        when(disbursementService.create(any())).thenReturn(novemberPayout());

        mockMvc().perform(post("/api/disbursements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ownerId\":1,\"propertyId\":10,\"amount\":1250,"
                                + "\"periodStart\":\"2026-11-01\",\"periodEnd\":\"2026-11-30\","
                                + "\"paidOn\":\"2026-12-05\",\"reference\":\"CHK-1042\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerName").value("Carla Nguyen"))
                .andExpect(jsonPath("$.propertyName").value("Maple Court Apartments"))
                .andExpect(jsonPath("$.reference").value("CHK-1042"));

        ArgumentCaptor<CreateDisbursementRequest> captor =
                ArgumentCaptor.forClass(CreateDisbursementRequest.class);
        verify(disbursementService).create(captor.capture());
        assertThat(captor.getValue().ownerId()).isEqualTo(1L);
        assertThat(captor.getValue().propertyId()).isEqualTo(10L);
        assertThat(captor.getValue().amount()).isEqualByComparingTo("1250.00");
        assertThat(captor.getValue().periodStart()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(captor.getValue().periodEnd()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(captor.getValue().paidOn()).isEqualTo(LocalDate.of(2026, 12, 5));
        assertThat(captor.getValue().reference()).isEqualTo("CHK-1042");
    }

    @Test
    void minimalPayoutOmitsOptionalFields() throws Exception {
        DisbursementResponse first = new DisbursementResponse(2L, 1L, "Carla Nguyen", 10L,
                "Maple Court Apartments", new BigDecimal("800.00"), null, null,
                LocalDate.of(2026, 12, 21), null);
        when(disbursementService.create(any())).thenReturn(first);

        mockMvc().perform(post("/api/disbursements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ownerId\":1,\"propertyId\":10,\"amount\":800}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.periodStart").doesNotExist());

        ArgumentCaptor<CreateDisbursementRequest> captor =
                ArgumentCaptor.forClass(CreateDisbursementRequest.class);
        verify(disbursementService).create(captor.capture());
        assertThat(captor.getValue().periodStart()).isNull();
        assertThat(captor.getValue().periodEnd()).isNull();
        assertThat(captor.getValue().paidOn()).isNull(); // service defaults to today
        assertThat(captor.getValue().reference()).isNull();
    }

    @Test
    void negativeAmountIsInvalidRequest() throws Exception {
        mockMvc().perform(post("/api/disbursements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ownerId\":1,\"propertyId\":10,\"amount\":-5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void missingOwnerIdIsInvalidRequest() throws Exception {
        mockMvc().perform(post("/api/disbursements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"propertyId\":10,\"amount\":800}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void listReturnsDisbursementsEnvelope() throws Exception {
        when(disbursementService.findAll(null, null)).thenReturn(List.of(novemberPayout()));

        mockMvc().perform(get("/api/disbursements"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disbursements.length()").value(1))
                .andExpect(jsonPath("$.disbursements[0].ownerName").value("Carla Nguyen"))
                .andExpect(jsonPath("$.disbursements[0].amount").value(1250.00));
    }

    @Test
    void listForwardsBothFilters() throws Exception {
        // Precedence (ownerId wins) is service behavior; the controller
        // just forwards whatever it is given.
        when(disbursementService.findAll(1L, 10L)).thenReturn(List.of(novemberPayout()));

        mockMvc().perform(get("/api/disbursements")
                        .param("ownerId", "1")
                        .param("propertyId", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disbursements.length()").value(1));

        verify(disbursementService).findAll(1L, 10L);
    }

    @Test
    void listByPropertyOnly() throws Exception {
        when(disbursementService.findAll(null, 10L)).thenReturn(List.of(novemberPayout()));

        mockMvc().perform(get("/api/disbursements").param("propertyId", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disbursements.length()").value(1));

        verify(disbursementService).findAll(null, 10L);
    }

    @Test
    void findReturnsSingleDisbursement() throws Exception {
        when(disbursementService.find(1L)).thenReturn(novemberPayout());

        mockMvc().perform(get("/api/disbursements/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.propertyName").value("Maple Court Apartments"));
    }

    @Test
    void unknownDisbursementIs404() throws Exception {
        when(disbursementService.find(99L)).thenThrow(new NotFoundException("Disbursement 99 not found."));

        mockMvc().perform(get("/api/disbursements/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("not_found"))
                .andExpect(jsonPath("$.message").value("Disbursement 99 not found."));
    }

    @Test
    void nonNumericIdIsInvalidRequest() throws Exception {
        mockMvc().perform(get("/api/disbursements/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"))
                .andExpect(jsonPath("$.message").value(
                        containsString("parameter 'id'")));
    }

    @Test
    void wrongHttpMethodIs405() throws Exception {
        // DELETE/PATCH have no mapping on disbursements (payouts are recorded,
        // not edited); the catch-all must not swallow those signals.
        mockMvc().perform(delete("/api/disbursements/1"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error").value("method_not_allowed"));
    }
}
