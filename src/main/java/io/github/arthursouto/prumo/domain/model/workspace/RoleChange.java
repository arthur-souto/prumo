package io.github.arthursouto.prumo.domain.model.workspace;

import java.util.UUID;

public record RoleChange(UUID userId, WorkspaceRole from, WorkspaceRole to) {

    public boolean changed() {
        return from != to;
    }
}
