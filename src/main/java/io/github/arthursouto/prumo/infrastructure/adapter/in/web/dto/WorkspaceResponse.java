package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.github.arthursouto.prumo.domain.model.workspace.Permission;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "A workspace as seen by the authenticated user")
public record WorkspaceResponse(
        UUID id,
        String name,
        String slug,
        String description,
        String avatarUrl,
        WorkspaceRole role,
        @Schema(description = "What the authenticated user may do here, computed from their role on every request. "
                + "A client shows or hides actions from this list instead of comparing roles.")
        List<Permission> permissions,
        int memberCount,
        Instant createdAt
) {

    public static WorkspaceResponse from(Workspace workspace, UUID viewerId) {
        return new WorkspaceResponse(
                workspace.getId(),
                workspace.getName(),
                workspace.getSlug(),
                workspace.getDescription(),
                workspace.getAvatarUrl(),
                workspace.roleOf(viewerId).orElse(null),
                List.copyOf(workspace.permissionsOf(viewerId)),
                workspace.getMembers().size(),
                workspace.getCreatedAt()
        );
    }
}
