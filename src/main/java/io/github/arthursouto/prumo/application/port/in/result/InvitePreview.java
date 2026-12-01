package io.github.arthursouto.prumo.application.port.in.result;

import io.github.arthursouto.prumo.domain.model.workspace.InviteState;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;

import java.time.Instant;

/** What someone holding the link may see before accepting: nothing about the workspace beyond its name. */
public record InvitePreview(String workspaceName, WorkspaceRole role, String invitedByName, InviteState state, Instant expiresAt) {
}
