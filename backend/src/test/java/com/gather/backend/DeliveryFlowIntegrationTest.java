package com.gather.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class DeliveryFlowIntegrationTest {
    private static final String DEMO_PASSWORD = "GatherDemo123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void multiRestaurantCheckoutPersistsPaymentAndCompletesDelivery()
            throws Exception {
        String customerToken = login(
                "customer@gather.test", DEMO_PASSWORD);
        String seededRestaurantToken = login(
                "restaurant@gather.test", DEMO_PASSWORD);
        String partnerToken = login("partner@gather.test", DEMO_PASSWORD);

        mockMvc.perform(put(
                                "/api/restaurants/R-BURGER/menu/"
                                        + "MENU-BURGER-VEG-BURGER")
                        .header(HttpHeaders.AUTHORIZATION,
                                bearer(seededRestaurantToken))
                        .contentType("application/json")
                        .content("""
                                {"name":"Veg Burger","price":240,
                                 "available":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true));

        String additionalRestaurantToken = registerRestaurant();
        MvcResult restaurantResult = mockMvc.perform(post("/api/restaurants")
                        .header(HttpHeaders.AUTHORIZATION,
                                bearer(additionalRestaurantToken))
                        .contentType("application/json")
                        .content("""
                                {"name":"Demo Noodles","x":1,"y":1,
                                 "open":true}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String restaurantId = objectMapper.readTree(
                        restaurantResult.getResponse().getContentAsString())
                .get("id").asText();

        MvcResult menuResult = mockMvc.perform(post(
                                "/api/restaurants/" + restaurantId + "/menu")
                        .header(HttpHeaders.AUTHORIZATION,
                                bearer(additionalRestaurantToken))
                        .contentType("application/json")
                        .content("""
                                {"name":"Veg Noodles","price":300,
                                 "available":true}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String menuItemId = objectMapper.readTree(
                        menuResult.getResponse().getContentAsString())
                .get("id").asText();

        mockMvc.perform(put("/api/customers/me/delivery-address")
                        .header(HttpHeaders.AUTHORIZATION,
                                bearer(customerToken))
                        .contentType("application/json")
                        .content("""
                                {"label":"Home","addressLine":"12 Demo Road",
                                 "city":"Bengaluru","postalCode":"560001",
                                 "latitude":12.9716,"longitude":77.5946}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.addressLine").value("12 Demo Road"));

        mockMvc.perform(post("/api/cart/items")
                        .header(HttpHeaders.AUTHORIZATION,
                                bearer(customerToken))
                        .contentType("application/json")
                        .content("""
                                {"menuItemId":"MENU-BURGER-VEG-BURGER",
                                 "quantity":1}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/cart/items")
                        .header(HttpHeaders.AUTHORIZATION,
                                bearer(customerToken))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(
                                Map.of("menuItemId", menuItemId,
                                        "quantity", 2))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.subtotal").value(840.0));

        MvcResult checkoutResult = mockMvc.perform(post("/api/checkout")
                        .header(HttpHeaders.AUTHORIZATION,
                                bearer(customerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentMode")
                        .value("LOCAL_SIMULATION"))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andReturn();
        JsonNode checkout = objectMapper.readTree(
                checkoutResult.getResponse().getContentAsString());
        assertTrue(checkout.get("amount").asLong() > 84000);
        String providerOrderId = checkout.get("providerOrderId").asText();

        String adminToken = login("admin@gather.test", DEMO_PASSWORD);
        mockMvc.perform(put("/api/admin/delivery-fee-strategy")
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType("application/json")
                        .content("""
                                {"strategy":"FLAT_RATE"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/checkout")
                        .header(HttpHeaders.AUTHORIZATION,
                                bearer(customerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.providerOrderId")
                        .value(providerOrderId));

        MvcResult paymentResult = mockMvc.perform(post("/api/payments/simulate")
                        .header(HttpHeaders.AUTHORIZATION,
                                bearer(customerToken))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "providerOrderId", providerOrderId,
                                "outcome", "SUCCESS"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CAPTURED"))
                .andExpect(jsonPath("$.orderIds.length()").value(2))
                .andReturn();
        JsonNode payment = objectMapper.readTree(
                paymentResult.getResponse().getContentAsString());
        String firstOrderId = payment.get("orderIds").get(0).asText();
        String secondOrderId = payment.get("orderIds").get(1).asText();
        assertNotEquals(firstOrderId, secondOrderId);

        MvcResult orderListResult = mockMvc.perform(get("/api/orders")
                        .header(HttpHeaders.AUTHORIZATION,
                                bearer(customerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn();
        JsonNode orders = objectMapper.readTree(
                orderListResult.getResponse().getContentAsString());
        double chargedTotal = 0.0;
        for (JsonNode order : orders) {
            chargedTotal += order.get("total").asDouble()
                    + order.get("fee").asDouble();
        }
        assertEquals(checkout.get("amount").asLong(),
                Math.round(chargedTotal * 100));
        mockMvc.perform(get("/api/admin/settings")
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.feeStrategy").value("FLAT_RATE"));
        mockMvc.perform(get("/api/partners/me/orders")
                        .header(HttpHeaders.AUTHORIZATION,
                                bearer(partnerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(patch("/api/partners/me/orders/"
                                + firstOrderId + "/status")
                        .header(HttpHeaders.AUTHORIZATION,
                                bearer(partnerToken))
                        .contentType("application/json")
                        .content("""
                                {"status":"PICKED_UP"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/partners/me/orders/"
                                + firstOrderId + "/location")
                        .header(HttpHeaders.AUTHORIZATION,
                                bearer(partnerToken))
                        .contentType("application/json")
                        .content("""
                                {"latitude":12.972,"longitude":77.595}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/orders/"
                                + firstOrderId + "/tracking")
                        .header(HttpHeaders.AUTHORIZATION,
                                bearer(customerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentLocation.latitude")
                        .value(12.972))
                .andExpect(jsonPath("$.destinationLatitude").value(12.9716));

        mockMvc.perform(patch("/api/partners/me/orders/"
                                + firstOrderId + "/status")
                        .header(HttpHeaders.AUTHORIZATION,
                                bearer(partnerToken))
                        .contentType("application/json")
                        .content("""
                                {"status":"DELIVERED"}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/orders/" + secondOrderId + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION,
                                bearer(customerToken)))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/payments/simulate")
                        .header(HttpHeaders.AUTHORIZATION,
                                bearer(customerToken))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "providerOrderId", providerOrderId,
                                "outcome", "SUCCESS"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderIds.length()").value(2));
        mockMvc.perform(post("/api/payments/simulate")
                        .header(HttpHeaders.AUTHORIZATION,
                                bearer(customerToken))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "providerOrderId", providerOrderId,
                                "outcome", "FAILURE"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        mockMvc.perform(get("/api/orders")
                        .header(HttpHeaders.AUTHORIZATION,
                                bearer(additionalRestaurantToken)))
                .andExpect(status().isForbidden());
    }

    private String registerRestaurant() throws Exception {
        MvcResult result = mockMvc.perform(post(
                                "/api/auth/register/restaurant")
                        .contentType("application/json")
                        .content("""
                                {"email":"flow-restaurant@gather.test",
                                 "password":"FlowPassword123",
                                 "name":"Flow Restaurant","x":0,"y":0}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(
                        result.getResponse().getContentAsString())
                .get("accessToken").asText();
    }

    private String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(
                                Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(
                        result.getResponse().getContentAsString())
                .get("accessToken").asText();
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }
}
