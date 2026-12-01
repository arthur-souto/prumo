package io.github.arthursouto.prumo.application.port.in.command;

import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;

import java.util.UUID;

public record ChangeMemberRoleCommand(UUID userId, UUID workspaceId, UUID memberId, WorkspaceRole role) {
}
