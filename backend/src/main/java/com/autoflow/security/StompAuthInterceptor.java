package com.autoflow.security;

import com.autoflow.repository.ExecutionRepository;
import io.jsonwebtoken.JwtException;
import java.security.Principal;
import java.util.List;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Authenticates STOMP CONNECT frames with the JWT and only lets users subscribe to the
 * log topics of executions they own. Clients may not publish to the broker.
 */
@Component
public class StompAuthInterceptor implements ChannelInterceptor {

    private static final String EXECUTION_TOPIC_PREFIX = "/topic/executions/";

    private final JwtService jwtService;
    private final ExecutionRepository executionRepository;

    public StompAuthInterceptor(JwtService jwtService, ExecutionRepository executionRepository) {
        this.jwtService = jwtService;
        this.executionRepository = executionRepository;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        StompCommand command = accessor.getCommand();
        if (StompCommand.CONNECT.equals(command)) {
            authenticate(accessor);
        } else if (StompCommand.SUBSCRIBE.equals(command)) {
            authorizeSubscription(accessor);
        } else if (StompCommand.SEND.equals(command)) {
            throw new MessagingException("Publishing is not allowed");
        }
        return message;
    }

    private void authenticate(StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw new MessagingException("Missing bearer token");
        }
        try {
            AuthenticatedUser user = jwtService.parse(header.substring(7));
            accessor.setUser(new UsernamePasswordAuthenticationToken(user.id(), null, List.of()));
        } catch (JwtException | IllegalArgumentException ex) {
            throw new MessagingException("Invalid token");
        }
    }

    private void authorizeSubscription(StompHeaderAccessor accessor) {
        Principal principal = accessor.getUser();
        String destination = accessor.getDestination();
        if (principal == null || destination == null || !destination.startsWith(EXECUTION_TOPIC_PREFIX)) {
            throw new MessagingException("Subscription not permitted");
        }
        String executionId = destination.substring(EXECUTION_TOPIC_PREFIX.length());
        if (!executionRepository.existsByIdAndUserId(executionId, principal.getName())) {
            throw new MessagingException("Subscription not permitted");
        }
    }
}
