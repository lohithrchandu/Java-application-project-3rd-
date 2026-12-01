package com.gather.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gather.backend.persistence.ApplicationSnapshot;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RestaurantControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void customerListsSeededRestaurants() throws Exception {
        mockMvc.perform(get("/api/restaurants")
                        .header("Authorization", "Bearer " + customerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[0].id").value("R-PIZZA"))
                .andExpect(jsonPath("$[0].name").value("Pizza House"))
                .andExpect(jsonPath("$[0].x").value(0.0))
                .andExpect(jsonPath("$[0].y").value(0.0))
                .andExpect(jsonPath("$[0].open").value(true));
    }

    @Test
    void returnsStableMenuDtosWithExplicitAvailability() throws Exception {
        mockMvc.perform(get("/api/restaurants/R-PIZZA/menu")
                        .header("Authorization", "Bearer " + customerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id")
                        .value("MENU-PIZZA-MARGHERITA"))
                .andExpect(jsonPath("$[0].name")
                        .value("Margherita Pizza"))
                .andExpect(jsonPath("$[0].price").value(350.0))
                .andExpect(jsonPath("$[0].available").value(true));
    }

    @Test
    void customerCanAddDefaultSeededMenuItemToCart() throws Exception {
        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + customerToken())
                        .contentType("application/json")
                        .content("""
                                {"menuItemId":"MENU-PIZZA-MARGHERITA",
                                 "quantity":1}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].menuItemId")
                        .value("MENU-PIZZA-MARGHERITA"))
                .andExpect(jsonPath("$.items[0].quantity").value(1));
    }

    @Test
    void legacySnapshotsUseTheInitialSchemaVersion() throws Exception {
        ApplicationSnapshot snapshot = objectMapper.readValue(
                "{\"feeStrategy\":\"DISTANCE_BASED\"}",
                ApplicationSnapshot.class);

        assertEquals(0, snapshot.schemaVersion());
    }

    @Test
    void unknownRestaurantReturnsNotFoundErrorDto() throws Exception {
        mockMvc.perform(get("/api/restaurants/UNKNOWN/menu")
                        .header("Authorization", "Bearer " + customerToken()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message")
                        .value("Restaurant not found: UNKNOWN"))
                .andExpect(jsonPath("$.details").doesNotExist());
    }

    private String customerToken() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("""
                                {"email":"customer@gather.test",
                                 "password":"GatherDemo123!"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode response = objectMapper.readTree(
                result.getResponse().getContentAsString());
        return response.get("accessToken").asText();
    }
}
