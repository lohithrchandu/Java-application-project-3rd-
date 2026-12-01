package com.gather.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gather.backend.auth.InMemoryUserStore;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AuthControllerTest {
    private static final String DEMO_PASSWORD = "GatherDemo123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private InMemoryUserStore userStore;

    @Test
    void loginReturnsFrontendCompatibleTokenAndBCryptPasswordIsStored()
            throws Exception {
        String token = loginToken("customer@gather.test", DEMO_PASSWORD);
        var decoded = jwtDecoder.decode(token);

        assertEquals("customer@gather.test", decoded.getSubject());
        assertEquals("CUSTOMER", decoded.getClaimAsString("role"));
        assertNotNull(decoded.getExpiresAt());
        assertTrue(decoded.getClaims().containsKey("exp"));
        assertTrue(!decoded.getClaims().containsKey("email"));

        String passwordHash = userStore.findByEmail("customer@gather.test")
                .orElseThrow().passwordHash();
        assertNotEquals(DEMO_PASSWORD, passwordHash);
        assertTrue(passwordHash.startsWith("$2"));
    }

    @Test
    void loginRejectsIncorrectPasswordWithJson401() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("""
                                {"email":"customer@gather.test",
                                 "password":"wrong-password"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message")
                        .value("Email or password is incorrect"));
    }

    @Test
    void restaurantsRequireCustomerRole() throws Exception {
        mockMvc.perform(get("/api/restaurants"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/restaurants")
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer " + loginToken(
                                        "customer@gather.test", DEMO_PASSWORD)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/restaurants")
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer " + loginToken(
                                        "restaurant@gather.test",
                                        DEMO_PASSWORD)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));
    }

    @Test
    void menusAllowCustomersAndOnlyOwnedRestaurantAccounts()
            throws Exception {
        mockMvc.perform(get("/api/restaurants/R-PIZZA/menu")
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer " + loginToken(
                                        "customer@gather.test", DEMO_PASSWORD)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/restaurants/R-BURGER/menu")
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer " + loginToken(
                                        "restaurant@gather.test",
                                        DEMO_PASSWORD)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/restaurants/R-PIZZA/menu")
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer " + loginToken(
                                        "restaurant@gather.test",
                                        DEMO_PASSWORD)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));

        mockMvc.perform(get("/api/restaurants/R-BURGER/menu")
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer " + loginToken(
                                        "partner@gather.test", DEMO_PASSWORD)))
                        .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/restaurants/R-BURGER/menu")
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer " + loginToken(
                                        "admin@gather.test", DEMO_PASSWORD)))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerRegistrationCreatesAccountAndAdminCannotSelfRegister()
            throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content("""
                                {"email":"new-customer@gather.test",
                                 "password":"NewPassword123",
                                 "name":"New Customer"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        mockMvc.perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content("""
                                {"email":"new-customer@gather.test",
                                 "password":"NewPassword123",
                                 "name":"New Customer"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        mockMvc.perform(post("/api/auth/register/admin")
                        .contentType("application/json")
                        .content("""
                                {"email":"attacker@gather.test",
                                 "password":"NewPassword123",
                                 "name":"Admin"}
                                """))
                .andExpect(status().isUnauthorized());

        assertTrue(userStore.findByEmail("attacker@gather.test").isEmpty());
    }

    @Test
    void restaurantAndPartnerRegistrationReturnTheirFixedRoles()
            throws Exception {
        mockMvc.perform(post("/api/auth/register/restaurant")
                        .contentType("application/json")
                        .content("""
                                {"email":"new-restaurant@gather.test",
                                 "password":"NewPassword123",
                                 "name":"New Restaurant","x":2.5,"y":3}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("RESTAURANT"));

        mockMvc.perform(post("/api/auth/register/partner")
                        .contentType("application/json")
                        .content("""
                                {"email":"new-partner@gather.test",
                                 "password":"NewPassword123",
                                 "name":"New Partner","x":2,"y":3,
                                 "category":"SCOOTER"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("DELIVERY_PARTNER"));
    }

    @Test
    void expiredTokenGetsJson401() throws Exception {
        Instant expiredAt = Instant.now().minusSeconds(120);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject("customer@gather.test")
                .claim("role", "CUSTOMER")
                .issuedAt(expiredAt.minusSeconds(60))
                .expiresAt(expiredAt)
                .build();
        String expiredToken = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();

        mockMvc.perform(get("/api/restaurants")
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
    }

    @Test
    void corsAllowsAuthorizationHeaderFromViteOrigin() throws Exception {
        mockMvc.perform(options("/api/restaurants")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD,
                                "GET")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS,
                                "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                        "http://localhost:5173"))
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS,
                        org.hamcrest.Matchers.containsStringIgnoringCase(
                                "authorization")));
    }

    private String loginToken(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(
                                java.util.Map.of(
                                        "email", email,
                                        "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode response = objectMapper.readTree(
                result.getResponse().getContentAsString());
        return response.get("accessToken").asText();
    }
}
