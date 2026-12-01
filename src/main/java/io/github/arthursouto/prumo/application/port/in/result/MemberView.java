package io.github.arthursouto.prumo.application.port.in.result;

import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;

import java.time.Instant;
import java.util.UUID;

/** A member as the workspace shows it to its other members: who, how to reach them, their role and since when. */
public record MemberView(UUID userId, String name, String avatarUrl, WorkspaceRole role, String email, Instant joinedAt) {
}
