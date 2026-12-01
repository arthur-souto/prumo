package io.github.arthursouto.prumo.application.port.in.command;

import java.util.UUID;

public record RemoveWorkspaceMemberCommand(UUID userId, UUID workspaceId, UUID memberId) {
}
