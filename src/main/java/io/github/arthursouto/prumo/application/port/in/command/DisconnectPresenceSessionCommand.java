package io.github.arthursouto.prumo.application.port.in.command;

import java.util.UUID;

public record DisconnectPresenceSessionCommand(UUID workspaceId, UUID userId, UUID sessionId) {
}
