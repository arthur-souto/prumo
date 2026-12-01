package io.github.arthursouto.prumo.application.port.in.command;

import java.util.UUID;

public record ReissueInviteCommand(UUID userId, UUID workspaceId, UUID inviteId) {
}
