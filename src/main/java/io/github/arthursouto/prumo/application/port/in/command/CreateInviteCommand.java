package io.github.arthursouto.prumo.application.port.in.command;

import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;

import java.util.UUID;

public record CreateInviteCommand(UUID userId, UUID workspaceId, String email, WorkspaceRole role) {
}
