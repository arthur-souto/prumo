package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import io.github.arthursouto.prumo.application.port.in.SendPresenceHeartbeatUseCase;
import io.github.arthursouto.prumo.application.port.in.command.SendPresenceHeartbeatCommand;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.api.PresenceApi;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.PresenceHeartbeatRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;
import java.util.UUID;

@RestController
public class PresenceController implements PresenceApi {

    private final SendPresenceHeartbeatUseCase sendHeartbeat;

    public PresenceController(SendPresenceHeartbeatUseCase sendHeartbeat) {
        this.sendHeartbeat = sendHeartbeat;
    }

    @Override
    public ResponseEntity<Void> heartbeat(Authentication authentication, UUID workspaceId, PresenceHeartbeatRequest request) {
        String storyKey = request.storyKey() == null ? null : request.storyKey().toUpperCase(Locale.ROOT);
        sendHeartbeat.execute(new SendPresenceHeartbeatCommand(UUID.fromString(authentication.getName()), workspaceId,
                request.sessionId(), storyKey, request.editing()));
        return ResponseEntity.noContent().build();
    }
}
