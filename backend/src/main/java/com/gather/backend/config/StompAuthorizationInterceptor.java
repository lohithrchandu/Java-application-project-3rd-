package com.gather.backend.config;

import com.gather.backend.auth.UserRole;
import com.gather.backend.service.DeliveryPlatformService;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Component;

@Component
public class StompAuthorizationInterceptor implements ChannelInterceptor {
    private static final Pattern LOCATION_TOPIC = Pattern.compile(
            "^/topic/orders/([^/]+)/location$");

    private final JwtDecoder jwtDecoder;
    private final DeliveryPlatformService platform;

    public StompAuthorizationInterceptor(
            JwtDecoder jwtDecoder,
            DeliveryPlatformService platform) {
        this.jwtDecoder = jwtDecoder;
        this.platform = platform;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(message);
        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            authenticate(accessor);
        } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            authorizeSubscription(accessor);
        }
        return message;
    }

    private void authenticate(StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw new AccessDeniedException(
                    "A Bearer token is required for WebSocket connections");
        }
        Jwt jwt = jwtDecoder.decode(header.substring("Bearer ".length()));
        UserRole role = UserRole.valueOf(jwt.getClaimAsString("role"));
        accessor.setUser(new UsernamePasswordAuthenticationToken(
                jwt.getSubject(),
                null,
                AuthorityUtils.createAuthorityList("ROLE_" + role.name())));
    }

    private void authorizeSubscription(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        Matcher matcher = destination == null
                ? null : LOCATION_TOPIC.matcher(destination);
        if (accessor.getUser() == null || matcher == null
                || !matcher.matches()) {
            throw new AccessDeniedException(
                    "Only order location topics may be subscribed to");
        }
        if (!(accessor.getUser() instanceof Authentication authentication)) {
            throw new AccessDeniedException(
                    "Authentication is required for WebSocket subscriptions");
        }
        String roleName = authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .filter(authority -> authority.startsWith("ROLE_"))
                .map(authority -> authority.substring("ROLE_".length()))
                .findFirst()
                .orElseThrow(() -> new AccessDeniedException(
                        "A role is required for WebSocket subscriptions"));
        if (!platform.canAccessOrder(
                authentication.getName(),
                UserRole.valueOf(roleName),
                matcher.group(1))) {
            throw new AccessDeniedException(
                    "The caller does not own this order");
        }
    }
}
