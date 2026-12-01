package io.github.arthursouto.prumo.application.port.in.result;

import io.github.arthursouto.prumo.domain.model.workspace.InviteState;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;

import java.time.Instant;
import java.util.UUID;

public record InviteView(UUID id,
                         String email,
                         WorkspaceRole role,
                         InviteState state,
                         UUID invitedById,
                         String invitedByName,
                         Instant createdAt,
                         Instant expiresAt) {
}
