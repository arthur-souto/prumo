package io.github.arthursouto.prumo.application.port.in.result;

import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;

import java.util.UUID;

/**
 * Where the person landed. {@code alreadyMember} means they belonged to the workspace before: nothing changed, their
 * role stays the one they had and the invite was left untouched.
 */
public record AcceptedInvite(UUID workspaceId, WorkspaceRole role, boolean alreadyMember) {
}
