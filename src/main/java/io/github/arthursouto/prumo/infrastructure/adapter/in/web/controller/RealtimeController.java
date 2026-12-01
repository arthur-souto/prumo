package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import io.github.arthursouto.prumo.application.port.in.OpenRealtimeChannelUseCase;
import io.github.arthursouto.prumo.application.port.in.command.OpenRealtimeChannelCommand;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeStream;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.api.RealtimeApi;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.realtime.SseEmitterRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.UUID;

@RestController
public class RealtimeController implements RealtimeApi {

    private final OpenRealtimeChannelUseCase openChannel;
    private final SseEmitterRegistry registry;

    public RealtimeController(OpenRealtimeChannelUseCase openChannel, SseEmitterRegistry registry) {
        this.openChannel = openChannel;
        this.registry = registry;
    }

    @Override
    public SseEmitter connect(Authentication authentication, UUID workspaceId, UUID sessionId) {
        // The expiry is read once, here: the stream closes at it and the browser reconnects with a renewed token
        Instant expiresAt = authentication instanceof JwtAuthenticationToken token ? token.getToken().getExpiresAt() : null;
        if (expiresAt == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        UUID userId = UUID.fromString(authentication.getName());
        RealtimeStream stream = openChannel.execute(new OpenRealtimeChannelCommand(userId, workspaceId, sessionId, expiresAt));
        return registry.emitter(stream);
    }
}
