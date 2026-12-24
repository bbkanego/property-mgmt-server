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

import com.propertymanagement.server.domain.PaymentMethod;
import com.propertymanagement.server.exception.ConflictException;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.service.PaymentService;
import com.propertymanagement.server.web.dto.CreatePaymentRequest;
import com.propertymanagement.server.web.dto.PaymentResponse;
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
 * Cash-incoming surface over HTTP: paidOn defaults to today, chargeIds bind
 * charges to settle, settlement conflicts surface as 409, and the shared
 * error contract (404/400/405/type-mismatch) is pinned the same way as the
 * other controllers.
 */
@ExtendWith(MockitoExtension.class)
class PaymentControllerTest {

    @Mock
    PaymentService paymentService;

    private MockMvc mockMvc() {
        return MockMvcBuilders
                .standaloneSetup(new PaymentController(paymentService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private PaymentResponse receipt() {
        return new PaymentResponse(1L, 10L, new BigDecimal("1875.00"),
                LocalDate.of(2026, 12, 20), PaymentMethod.BANK_TRANSFER, null, List.of(1L, 2L));
    }

    @Test
    void createRecordsPaymentAndSettledCharges() throws Exception {
        when(paymentService.create(any())).thenReturn(receipt());

        mockMvc().perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"leaseId\":10,\"amount\":1875,"
                                + "\"paidOn\":\"2026-12-20\",\"paymentMethod\":\"BANK_TRANSFER\","
                                + "\"chargeIds\":[1,2]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentMethod").value("BANK_TRANSFER"));
        // paidOn travels through the request captor, not response JSON — the
        // standalone ObjectMapper renders LocalDate as [2026,12,20].

        ArgumentCaptor<CreatePaymentRequest> captor =
                ArgumentCaptor.forClass(CreatePaymentRequest.class);
        verify(paymentService).create(captor.capture());
        assertThat(captor.getValue().leaseId()).isEqualTo(10L);
        assertThat(captor.getValue().amount()).isEqualByComparingTo("1875.00");
        assertThat(captor.getValue().paidOn()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(captor.getValue().paymentMethod()).isEqualTo(PaymentMethod.BANK_TRANSFER);
        assertThat(captor.getValue().chargeIds()).containsExactly(1L, 2L);
    }

    @Test
    void createWithoutPaidOnPassesNullToTheService() throws Exception {
        PaymentResponse today = new PaymentResponse(1L, 10L, new BigDecimal("1800.00"),
                LocalDate.now(), PaymentMethod.CASH, null, List.of());
        when(paymentService.create(any())).thenReturn(today);

        mockMvc().perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"leaseId\":10,\"amount\":1800,"
                                + "\"paymentMethod\":\"CASH\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentMethod").value("CASH"));

        ArgumentCaptor<CreatePaymentRequest> captor =
                ArgumentCaptor.forClass(CreatePaymentRequest.class);
        verify(paymentService).create(captor.capture());
        // The controller must not invent a date — PaymentService.create
        // defaults paidOn to today (pinned in PaymentServiceTest).
        assertThat(captor.getValue().paidOn()).isNull();
    }

    @Test
    void settleCrossLeaseChargeIs409() throws Exception {
        when(paymentService.create(any())).thenThrow(new ConflictException(
                "Charge 5 belongs to lease 2, not lease 1."));

        mockMvc().perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"leaseId\":1,\"amount\":1800,"
                                + "\"paymentMethod\":\"CASH\",\"chargeIds\":[5]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("conflict"))
                .andExpect(jsonPath("$.message").value(
                        containsString("belongs to lease")));
    }

    @Test
    void listReturnsAllPayments() throws Exception {
        when(paymentService.findAll(null, null)).thenReturn(List.of(receipt()));

        mockMvc().perform(get("/api/payments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].settledChargeIds").isArray())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void listNarrowsToLeaseLedger() throws Exception {
        when(paymentService.findAll(10L, null)).thenReturn(List.of(receipt()));

        mockMvc().perform(get("/api/payments").param("leaseId", "10"))
                .andExpect(status().isOk());

        verify(paymentService).findAll(10L, null);
    }

    @Test
    void listForwardsBothFilters() throws Exception {
        // The controller passes both params through; chargeId winning over
        // leaseId is a service-side rule (pinned in PaymentServiceTest).
        when(paymentService.findAll(10L, 5L)).thenReturn(List.of(receipt()));

        mockMvc().perform(get("/api/payments")
                        .param("leaseId", "10")
                        .param("chargeId", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].settledChargeIds").isArray());

        verify(paymentService).findAll(10L, 5L);
    }

    @Test
    void findReturnsSinglePayment() throws Exception {
        when(paymentService.find(1L)).thenReturn(receipt());

        mockMvc().perform(get("/api/payments/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.amount").value(1875.00));
    }

    @Test
    void missingPaymentIs404() throws Exception {
        when(paymentService.find(99L)).thenThrow(new NotFoundException("Payment 99 not found."));

        mockMvc().perform(get("/api/payments/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("not_found"))
                .andExpect(jsonPath("$.message").value("Payment 99 not found."));
    }

    @Test
    void wrongHttpMethodIs405() throws Exception {
        // PATCH/DELETE have no mapping on payments; the catch-all must not
        // swallow Spring's method-not-supported signal into internal_error.
        mockMvc().perform(delete("/api/payments/1"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error").value("method_not_allowed"));
    }

    @Test
    void nonNumericIdIsInvalidRequest() throws Exception {
        // A path variable that cannot bind to Long is a client error, not a
        // server fault — the catch-all internal_error handler must not see it.
        mockMvc().perform(get("/api/payments/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"))
                .andExpect(jsonPath("$.message").value(
                        containsString("parameter 'id'")));
    }
}
