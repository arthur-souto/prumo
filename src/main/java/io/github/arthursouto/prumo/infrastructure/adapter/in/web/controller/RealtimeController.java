package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import io.github.arthursouto.prumo.application.port.in.OpenRealtimeChannelUseCase;
import io.github.arthursouto.prumo.application.port.in.command.OpenRealtimeChannelCommand;
import io.github.arthursouto.prumo.application.port.out.realtime.EventPosition;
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
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

@RestController
public class RealtimeController implements RealtimeApi {

    private static final Pattern UUID_TEXT = Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final Pattern VERSION_TEXT = Pattern.compile("\\d{1,15}");

    private final OpenRealtimeChannelUseCase openChannel;
    private final SseEmitterRegistry registry;

    public RealtimeController(OpenRealtimeChannelUseCase openChannel, SseEmitterRegistry registry) {
        this.openChannel = openChannel;
        this.registry = registry;
    }

    @Override
    public SseEmitter connect(Authentication authentication, UUID workspaceId, UUID sessionId, String epoch, String since) {
        EventPosition resumeFrom = resumeFrom(epoch, since);

        // The expiry is read once, here: the stream closes at it and the browser reconnects with a renewed token
        Instant expiresAt = authentication instanceof JwtAuthenticationToken token ? token.getToken().getExpiresAt() : null;
        if (expiresAt == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        UUID userId = UUID.fromString(authentication.getName());
        RealtimeStream stream = openChannel.execute(new OpenRealtimeChannelCommand(userId, workspaceId, sessionId, expiresAt, resumeFrom));
        return registry.emitter(stream);
    }

    /**
     * Both or neither: an epoch is a UUID and since a non-negative version. Anything else is 400 with a fixed message,
     * so the raw values are never echoed back.
     */
    private static EventPosition resumeFrom(String epoch, String since) {
        if (epoch == null && since == null) {
            return null;
        }
        if (epoch == null || since == null || !UUID_TEXT.matcher(epoch).matches() || !VERSION_TEXT.matcher(since).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "epoch and since must be a UUID and a version");
        }
        return new EventPosition(epoch.toLowerCase(Locale.ROOT), Long.parseLong(since));
    }
}
