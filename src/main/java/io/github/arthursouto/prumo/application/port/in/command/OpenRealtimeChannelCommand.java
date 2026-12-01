package io.github.arthursouto.prumo.application.port.in.command;

import java.time.Instant;
import java.util.UUID;

/**
 * @param expiresAt when the token used to connect expires, taken from the authenticated principal
 */
public record OpenRealtimeChannelCommand(UUID userId, UUID workspaceId, UUID sessionId, Instant expiresAt) {
}
