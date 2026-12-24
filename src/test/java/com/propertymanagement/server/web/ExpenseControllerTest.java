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
import com.propertymanagement.server.service.ExpenseService;
import com.propertymanagement.server.web.dto.CreateExpenseRequest;
import com.propertymanagement.server.web.dto.ExpenseResponse;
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
 * The payout surface over HTTP: POST is 201 with the expense date carried
 * through the request captor (response-body dates are not asserted — see
 * ChargeControllerTest for the JSR-310 rationale), the ?workOrderId= /
 * ?vendorId= filters pass through with both honored (precedence is service
 * behavior), and the 400 (amount floor) / 404 / 405 paths pin the shared
 * error contract.
 */
@ExtendWith(MockitoExtension.class)
class ExpenseControllerTest {

    @Mock
    ExpenseService expenseService;

    private MockMvc mockMvc() {
        return MockMvcBuilders
                .standaloneSetup(new ExpenseController(expenseService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private ExpenseResponse faucetRepair() {
        return new ExpenseResponse(1L, 3L, "Ace Plumbing", 7L, "Faucet repair",
                new BigDecimal("180.00"), LocalDate.of(2026, 12, 15), "INV-7788");
    }

    @Test
    void createIsCreated() throws Exception {
        when(expenseService.create(any())).thenReturn(faucetRepair());

        mockMvc().perform(post("/api/expenses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vendorId\":3,\"workOrderId\":7,"
                                + "\"description\":\"Faucet repair\",\"amount\":180,"
                                + "\"expenseDate\":\"2026-12-15\",\"invoiceNumber\":\"INV-7788\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vendorName").value("Ace Plumbing"))
                .andExpect(jsonPath("$.workOrderId").value(7))
                .andExpect(jsonPath("$.invoiceNumber").value("INV-7788"));

        ArgumentCaptor<CreateExpenseRequest> captor =
                ArgumentCaptor.forClass(CreateExpenseRequest.class);
        verify(expenseService).create(captor.capture());
        assertThat(captor.getValue().vendorId()).isEqualTo(3L);
        assertThat(captor.getValue().amount()).isEqualByComparingTo("180.00");
        assertThat(captor.getValue().expenseDate()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(captor.getValue().invoiceNumber()).isEqualTo("INV-7788");
    }

    @Test
    void directCostOmitsWorkOrder() throws Exception {
        ExpenseResponse direct = new ExpenseResponse(2L, 3L, "Ace Plumbing", null,
                "Phone call", new BigDecimal("35.00"), LocalDate.of(2026, 12, 20), null);
        when(expenseService.create(any())).thenReturn(direct);

        mockMvc().perform(post("/api/expenses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vendorId\":3,\"description\":\"Phone call\","
                                + "\"amount\":35}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.workOrderId").doesNotExist());

        ArgumentCaptor<CreateExpenseRequest> captor =
                ArgumentCaptor.forClass(CreateExpenseRequest.class);
        verify(expenseService).create(captor.capture());
        assertThat(captor.getValue().workOrderId()).isNull();
        assertThat(captor.getValue().expenseDate()).isNull(); // service defaults to today
    }

    @Test
    void negativeAmountIsInvalidRequest() throws Exception {
        mockMvc().perform(post("/api/expenses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vendorId\":3,\"description\":\"Fee\","
                                + "\"amount\":-5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void missingVendorIdIsInvalidRequest() throws Exception {
        mockMvc().perform(post("/api/expenses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"Fee\",\"amount\":5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void listReturnsAllExpenses() throws Exception {
        when(expenseService.findAll(null, null)).thenReturn(List.of(faucetRepair()));

        mockMvc().perform(get("/api/expenses"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].vendorName").value("Ace Plumbing"))
                .andExpect(jsonPath("$[0].amount").value(180.00));
    }

    @Test
    void listForwardsBothFilters() throws Exception {
        // Precedence (workOrderId wins) is service behavior; the controller
        // just forwards whatever it is given.
        when(expenseService.findAll(7L, 3L)).thenReturn(List.of(faucetRepair()));

        mockMvc().perform(get("/api/expenses")
                        .param("workOrderId", "7")
                        .param("vendorId", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        verify(expenseService).findAll(7L, 3L);
    }

    @Test
    void listByVendorOnly() throws Exception {
        when(expenseService.findAll(null, 3L)).thenReturn(List.of(faucetRepair()));

        mockMvc().perform(get("/api/expenses").param("vendorId", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        verify(expenseService).findAll(null, 3L);
    }

    @Test
    void findReturnsSingleExpense() throws Exception {
        when(expenseService.find(1L)).thenReturn(faucetRepair());

        mockMvc().perform(get("/api/expenses/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.vendorName").value("Ace Plumbing"));
    }

    @Test
    void unknownExpenseIs404() throws Exception {
        when(expenseService.find(99L)).thenThrow(new NotFoundException("Expense 99 not found."));

        mockMvc().perform(get("/api/expenses/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("not_found"))
                .andExpect(jsonPath("$.message").value("Expense 99 not found."));
    }

    @Test
    void nonNumericIdIsInvalidRequest() throws Exception {
        mockMvc().perform(get("/api/expenses/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"))
                .andExpect(jsonPath("$.message").value(
                        containsString("parameter 'id'")));
    }

    @Test
    void wrongHttpMethodIs405() throws Exception {
        // DELETE/PATCH have no mapping on expenses (payouts are recorded,
        // not edited); the catch-all must not swallow those signals.
        mockMvc().perform(delete("/api/expenses/1"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error").value("method_not_allowed"));
    }
}
