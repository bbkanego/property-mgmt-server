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

import com.propertymanagement.server.exception.NotFoundException;
import com.propertymanagement.server.service.VendorService;
import com.propertymanagement.server.web.dto.CreateVendorRequest;
import com.propertymanagement.server.web.dto.UpdateVendorRequest;
import com.propertymanagement.server.web.dto.VendorResponse;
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
 * The vendor registry surface over HTTP: POST is 201, PATCH omits fields
 * by passing nulls through to the service (patch semantics live there),
 * and the 404/400/405 paths pin the shared error contract.
 */
@ExtendWith(MockitoExtension.class)
class VendorControllerTest {

    @Mock
    VendorService vendorService;

    private MockMvc mockMvc() {
        return MockMvcBuilders
                .standaloneSetup(new VendorController(vendorService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private VendorResponse ace() {
        return new VendorResponse(1L, "Ace Plumbing", "ace@example.com", "555-0200");
    }

    @Test
    void createIsCreated() throws Exception {
        when(vendorService.create(any())).thenReturn(ace());

        mockMvc().perform(post("/api/vendors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ace Plumbing\",\"email\":\"ace@example.com\","
                                + "\"phone\":\"555-0200\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Ace Plumbing"))
                .andExpect(jsonPath("$.email").value("ace@example.com"));

        ArgumentCaptor<CreateVendorRequest> captor =
                ArgumentCaptor.forClass(CreateVendorRequest.class);
        verify(vendorService).create(captor.capture());
        assertThat(captor.getValue().name()).isEqualTo("Ace Plumbing");
        assertThat(captor.getValue().phone()).isEqualTo("555-0200");
    }

    @Test
    void missingNameIsInvalidRequest() throws Exception {
        mockMvc().perform(post("/api/vendors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ace@example.com\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void malformedEmailIsInvalidRequest() throws Exception {
        mockMvc().perform(post("/api/vendors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ace Plumbing\",\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void listReturnsAllVendors() throws Exception {
        when(vendorService.findAll()).thenReturn(List.of(ace()));

        mockMvc().perform(get("/api/vendors"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Ace Plumbing"))
                .andExpect(jsonPath("$[0].phone").value("555-0200"));
    }

    @Test
    void findReturnsSingleVendor() throws Exception {
        when(vendorService.find(1L)).thenReturn(ace());

        mockMvc().perform(get("/api/vendors/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.email").value("ace@example.com"));
    }

    @Test
    void updatePatchesOmittedFieldsAsNull() throws Exception {
        VendorResponse patched = new VendorResponse(1L, "Ace Plumbing", null, "555-0999");
        when(vendorService.update(eq(1L), any())).thenReturn(patched);

        mockMvc().perform(patch("/api/vendors/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"555-0999\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("555-0999"))
                .andExpect(jsonPath("$.name").value("Ace Plumbing"));

        ArgumentCaptor<UpdateVendorRequest> captor =
                ArgumentCaptor.forClass(UpdateVendorRequest.class);
        verify(vendorService).update(eq(1L), captor.capture());
        assertThat(captor.getValue().name()).isNull(); // omitted → service leaves it alone
        assertThat(captor.getValue().email()).isNull();
        assertThat(captor.getValue().phone()).isEqualTo("555-0999");
    }

    @Test
    void unknownVendorIs404() throws Exception {
        when(vendorService.find(99L)).thenThrow(new NotFoundException("Vendor 99 not found."));

        mockMvc().perform(get("/api/vendors/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("not_found"))
                .andExpect(jsonPath("$.message").value("Vendor 99 not found."));
    }

    @Test
    void nonNumericIdIsInvalidRequest() throws Exception {
        mockMvc().perform(get("/api/vendors/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"))
                .andExpect(jsonPath("$.message").value(
                        containsString("parameter 'id'")));
    }

    @Test
    void wrongHttpMethodIs405() throws Exception {
        // DELETE has no mapping on /api/vendors/{id}; the catch-all must not
        // swallow Spring's method-not-supported signal into internal_error.
        mockMvc().perform(delete("/api/vendors/1"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error").value("method_not_allowed"));
    }
}
