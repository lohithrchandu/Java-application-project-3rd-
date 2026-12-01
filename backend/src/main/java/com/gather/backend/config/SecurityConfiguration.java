package com.gather.backend.config;

import com.gather.backend.auth.InMemoryUserStore;
import com.gather.backend.auth.UserRole;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class SecurityConfiguration {
    @Bean
    SecretKey jwtSigningKey(
            @Value("${app.jwt.secret}") String secret) {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException(
                    "JWT secret must be at least 32 bytes");
        }
        return new SecretKeySpec(keyBytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtSigningKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSigningKey));
    }

    @Bean
    JwtDecoder jwtDecoder(
            SecretKey jwtSigningKey,
            InMemoryUserStore userStore) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withSecretKey(jwtSigningKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefault(),
                accountTokenValidator(userStore)));
        return decoder;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authoritiesConverter =
                new JwtGrantedAuthoritiesConverter();
        authoritiesConverter.setAuthoritiesClaimName("role");
        authoritiesConverter.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter =
                new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);
        return converter;
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationConverter jwtAuthenticationConverter,
            JsonAuthenticationEntryPoint authenticationEntryPoint,
            JsonAccessDeniedHandler accessDeniedHandler) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/auth/login",
                                "/api/auth/register",
                                "/api/auth/register/restaurant",
                                "/api/auth/register/partner").permitAll()
                        .requestMatchers("/ws", "/ws/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/restaurants")
                        .hasRole(UserRole.CUSTOMER.name())
                        .requestMatchers(HttpMethod.GET,
                                "/api/restaurants/mine",
                                "/api/restaurants/mine/orders")
                        .hasRole(UserRole.RESTAURANT.name())
                        .requestMatchers(HttpMethod.GET,
                                "/api/restaurants/*/menu")
                        .hasAnyRole(UserRole.CUSTOMER.name(),
                                UserRole.RESTAURANT.name())
                        .requestMatchers(HttpMethod.POST,
                                "/api/restaurants")
                        .hasRole(UserRole.RESTAURANT.name())
                        .requestMatchers(HttpMethod.PUT,
                                "/api/restaurants/*",
                                "/api/restaurants/*/menu/*")
                        .hasRole(UserRole.RESTAURANT.name())
                        .requestMatchers(HttpMethod.DELETE,
                                "/api/restaurants/*",
                                "/api/restaurants/*/menu/*")
                        .hasRole(UserRole.RESTAURANT.name())
                        .requestMatchers(HttpMethod.POST,
                                "/api/restaurants/*/menu")
                        .hasRole(UserRole.RESTAURANT.name())
                        .requestMatchers("/api/admin/**")
                        .hasRole(UserRole.ADMIN.name())
                        .requestMatchers("/api/cart", "/api/cart/**",
                                "/api/checkout", "/api/payments/**",
                                "/api/customers/me/**",
                                "/api/orders")
                        .hasRole(UserRole.CUSTOMER.name())
                        .requestMatchers(HttpMethod.POST,
                                "/api/orders/*/cancel")
                        .hasRole(UserRole.CUSTOMER.name())
                        .requestMatchers(HttpMethod.GET,
                                "/api/orders/*/payment")
                        .hasRole(UserRole.CUSTOMER.name())
                        .requestMatchers(HttpMethod.GET,
                                "/api/orders/*/tracking")
                        .hasAnyRole(UserRole.CUSTOMER.name(),
                                UserRole.RESTAURANT.name(),
                                UserRole.DELIVERY_PARTNER.name(),
                                UserRole.ADMIN.name())
                        .requestMatchers("/api/partners/me/**")
                        .hasRole(UserRole.DELIVERY_PARTNER.name())
                        .requestMatchers(HttpMethod.GET, "/api/partners")
                        .hasRole(UserRole.ADMIN.name())
                        .anyRequest().denyAll())
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                        .jwt(jwt -> jwt
                                .jwtAuthenticationConverter(
                                        jwtAuthenticationConverter)));
        return http.build();
    }

    private static OAuth2TokenValidator<Jwt> accountTokenValidator(
            InMemoryUserStore userStore) {
        return jwt -> {
            String subject = jwt.getSubject();
            String roleClaim = jwt.getClaimAsString("role");
            if (subject == null || roleClaim == null
                    || jwt.getExpiresAt() == null) {
                return invalidToken();
            }

            UserRole tokenRole;
            try {
                tokenRole = UserRole.valueOf(roleClaim);
            } catch (IllegalArgumentException exception) {
                return invalidToken();
            }

            return userStore.findByEmail(subject)
                    .filter(account -> account.role() == tokenRole)
                    .map(account -> OAuth2TokenValidatorResult.success())
                    .orElseGet(SecurityConfiguration::invalidToken);
        };
    }

    private static OAuth2TokenValidatorResult invalidToken() {
        return OAuth2TokenValidatorResult.failure(
                new OAuth2Error("invalid_token",
                        "Token is not valid for an active account", null));
    }
}
