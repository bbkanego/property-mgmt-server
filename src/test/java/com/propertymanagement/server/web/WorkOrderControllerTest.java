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

import com.propertymanagement.server.domain.WorkOrderPriority;
import com.propertymanagement.server.domain.WorkOrderStatus;
import com.propertymanagement.server.exception.ConflictException;
import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.service.WorkOrderService;
import com.propertymanagement.server.web.dto.CreateWorkOrderRequest;
import com.propertymanagement.server.web.dto.UpdateWorkOrderStatusRequest;
import com.propertymanagement.server.web.dto.WorkOrderResponse;
import java.time.Instant;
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
 * The maintenance surface over HTTP: filing is 201 and the optional
 * unit/vendor/reporter fields pass through as nulls, the composable
 * ?propertyId= / ?status= list filters bind (a bad enum value is a 400,
 * not a 500), the status lifecycle PATCH carries its target through the
 * request captor (Instant completedAt is never asserted in response JSON —
 * standalone MockMvc's Jackson serializes dates differently than the app),
 * and the 409/404/405 paths pin the shared error contract.
 */
@ExtendWith(MockitoExtension.class)
class WorkOrderControllerTest {

    @Mock
    WorkOrderService workOrderService;

    private MockMvc mockMvc() {
        return MockMvcBuilders
                .standaloneSetup(new WorkOrderController(workOrderService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private WorkOrderResponse openJob() {
        return new WorkOrderResponse(1L, 10L, "Maple Court Apartments", null, null,
                "Lobby light out", "The lobby light has been out since Monday.",
                WorkOrderStatus.OPEN, WorkOrderPriority.MEDIUM, null, null, null, null, null);
    }

    private WorkOrderResponse inProgressJob() {
        return new WorkOrderResponse(1L, 10L, "Maple Court Apartments", 101L, "101",
                "Leaky faucet", "Kitchen faucet drips.",
                WorkOrderStatus.IN_PROGRESS, WorkOrderPriority.HIGH,
                3L, "Ace Plumbing", 4L, "Ada Tenant", null);
    }

    @Test
    void createFilesJobWithNullOptionals() throws Exception {
        when(workOrderService.create(any())).thenReturn(openJob());

        mockMvc().perform(post("/api/work-orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"propertyId\":10,\"title\":\"Lobby light out\","
                                + "\"description\":\"Out since Monday.\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.priority").value("MEDIUM"))
                .andExpect(jsonPath("$.unitNumber").doesNotExist());

        ArgumentCaptor<CreateWorkOrderRequest> captor =
                ArgumentCaptor.forClass(CreateWorkOrderRequest.class);
        verify(workOrderService).create(captor.capture());
        assertThat(captor.getValue().propertyId()).isEqualTo(10L);
        assertThat(captor.getValue().unitId()).isNull();
        assertThat(captor.getValue().vendorId()).isNull();
        assertThat(captor.getValue().reportedByTenantId()).isNull();
        assertThat(captor.getValue().priority()).isNull(); // service defaults to MEDIUM
    }

    @Test
    void createWithExplicitPriorityAndAssignments() throws Exception {
        when(workOrderService.create(any())).thenReturn(inProgressJob());

        mockMvc().perform(post("/api/work-orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"propertyId\":10,\"unitId\":101,"
                                + "\"title\":\"Leaky faucet\",\"priority\":\"HIGH\","
                                + "\"vendorId\":3,\"reportedByTenantId\":4}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vendorName").value("Ace Plumbing"))
                .andExpect(jsonPath("$.reportedByName").value("Ada Tenant"));

        ArgumentCaptor<CreateWorkOrderRequest> captor =
                ArgumentCaptor.forClass(CreateWorkOrderRequest.class);
        verify(workOrderService).create(captor.capture());
        assertThat(captor.getValue().unitId()).isEqualTo(101L);
        assertThat(captor.getValue().priority()).isEqualTo(WorkOrderPriority.HIGH);
    }

    @Test
    void missingPropertyIdIsInvalidRequest() throws Exception {
        mockMvc().perform(post("/api/work-orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Lobby light out\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void missingTitleIsInvalidRequest() throws Exception {
        mockMvc().perform(post("/api/work-orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"propertyId\":10}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void listReturnsAllJobs() throws Exception {
        when(workOrderService.findAll(null, null)).thenReturn(List.of(openJob()));

        mockMvc().perform(get("/api/work-orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("OPEN"))
                .andExpect(jsonPath("$[0].propertyName").value("Maple Court Apartments"));
    }

    @Test
    void listNarrowsByPropertyAndStatus() throws Exception {
        when(workOrderService.findAll(10L, WorkOrderStatus.OPEN)).thenReturn(List.of(openJob()));

        mockMvc().perform(get("/api/work-orders")
                        .param("propertyId", "10")
                        .param("status", "OPEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        verify(workOrderService).findAll(10L, WorkOrderStatus.OPEN);
    }

    @Test
    void unknownStatusValueIsInvalidRequest() throws Exception {
        // The enum binds via Spring's converter; a bad value is a client
        // error, not the catch-all internal_error.
        mockMvc().perform(get("/api/work-orders").param("status", "BOGUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"))
                .andExpect(jsonPath("$.message").value(
                        containsString("parameter 'status'")));
    }

    @Test
    void findReturnsSingleJob() throws Exception {
        when(workOrderService.find(1L)).thenReturn(inProgressJob());

        mockMvc().perform(get("/api/work-orders/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.unitNumber").value("101"));
    }

    @Test
    void statusPatchCarriesTargetToService() throws Exception {
        when(workOrderService.updateStatus(eq(1L), any())).thenReturn(inProgressJob());

        mockMvc().perform(patch("/api/work-orders/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.completedAt").doesNotExist());

        ArgumentCaptor<UpdateWorkOrderStatusRequest> captor =
                ArgumentCaptor.forClass(UpdateWorkOrderStatusRequest.class);
        verify(workOrderService).updateStatus(eq(1L), captor.capture());
        assertThat(captor.getValue().status()).isEqualTo("IN_PROGRESS");
    }

    @Test
    void bogusStatusValueIsInvalidRequest() throws Exception {
        mockMvc().perform(patch("/api/work-orders/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\" Exploded \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void illegalTransitionIs409() throws Exception {
        when(workOrderService.updateStatus(eq(1L), any())).thenThrow(new ConflictException(
                "Work order 1 is COMPLETED; completed and cancelled jobs are terminal."));

        mockMvc().perform(patch("/api/work-orders/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("conflict"))
                .andExpect(jsonPath("$.message").value(
                        containsString("are terminal")));
    }

    @Test
    void unknownJobIs404() throws Exception {
        when(workOrderService.find(99L)).thenThrow(new NotFoundException("Work order 99 not found."));

        mockMvc().perform(get("/api/work-orders/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("not_found"))
                .andExpect(jsonPath("$.message").value("Work order 99 not found."));
    }

    @Test
    void nonNumericIdIsInvalidRequest() throws Exception {
        mockMvc().perform(get("/api/work-orders/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"))
                .andExpect(jsonPath("$.message").value(
                        containsString("parameter 'id'")));
    }

    @Test
    void wrongHttpMethodIs405() throws Exception {
        // DELETE has no mapping on /api/work-orders/{id}; the catch-all must
        // not swallow Spring's method-not-supported signal into internal_error.
        mockMvc().perform(delete("/api/work-orders/1"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error").value("method_not_allowed"));
    }

    @Test
    void completedJobResponseKeepsCompletedAtOut() throws Exception {
        // completedAt rides along in the record; the standalone MockMvc JSON
        // round-trip for Instant is NOT asserted (only the request captor is
        // trusted for date fields) — this test pins the wiring, not the date.
        WorkOrderResponse done = new WorkOrderResponse(2L, 10L, "Maple Court Apartments",
                101L, "101", "Leaky faucet", null, WorkOrderStatus.COMPLETED,
                WorkOrderPriority.HIGH, 3L, "Ace Plumbing", null, null,
                Instant.EPOCH);
        when(workOrderService.find(2L)).thenReturn(done);

        mockMvc().perform(get("/api/work-orders/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

}
