package com.propertymanagement.server.web;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.propertymanagement.server.service.PropertyService;
import com.propertymanagement.server.service.UnitService;
import com.propertymanagement.server.web.dto.PropertyDetailResponse;
import com.propertymanagement.server.web.dto.PropertyResponse;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * The Angular client reads response.properties from GET /api/properties —
 * the envelope contract must survive the move off DashboardController.
 */
@ExtendWith(MockitoExtension.class)
class PropertyControllerTest {

    @Mock
    PropertyService propertyService;

    @Mock
    UnitService unitService;

    private MockMvc mockMvc() {
        return MockMvcBuilders
                .standaloneSetup(new PropertyController(propertyService, unitService))
                .build();
    }

    @Test
    void propertiesReturnsEnvelopedList() throws Exception {
        when(propertyService.findAll()).thenReturn(List.of(
                new PropertyResponse(1L, "Maple Court Apartments", "12 Maple Court", 24, "active")));

        mockMvc().perform(get("/api/properties"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.properties.length()").value(1))
                .andExpect(jsonPath("$.properties[0].name").value("Maple Court Apartments"))
                .andExpect(jsonPath("$.properties[0].units").value(24))
                .andExpect(jsonPath("$.properties[0].status").value("active"));
    }

    @Test
    void createForwardsInitialUnitsAndReturnsDetail() throws Exception {
        when(propertyService.create(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PropertyDetailResponse(
                        1L, "Maple Court Apartments", "12 Maple Court", 1, "active", List.of()));

        mockMvc().perform(post("/api/properties")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Maple Court Apartments","address":"12 Maple Court",
                                 "units":[{"unitNumber":"101","monthlyRent":1800}]}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Maple Court Apartments"))
                .andExpect(jsonPath("$.units").value(1))
                .andExpect(jsonPath("$.status").value("active"));
    }

    @Test
    void patchForwardsBodyToService() throws Exception {
        when(propertyService.update(org.mockito.ArgumentMatchers.eq(1L),
                org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PropertyDetailResponse(
                        1L, "Maple Court Apartments", "12 Maple Court", 24, "maintenance", List.of()));

        mockMvc().perform(patch("/api/properties/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"maintenance\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("maintenance"));
    }

    @Test
    void deleteReturnsNoContent() throws Exception {
        mockMvc().perform(delete("/api/properties/1"))
                .andExpect(status().isNoContent());
    }
}
