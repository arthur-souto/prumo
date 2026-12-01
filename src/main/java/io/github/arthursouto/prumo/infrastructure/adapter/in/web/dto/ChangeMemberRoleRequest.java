package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record ChangeMemberRoleRequest(
        @Schema(description = "ADMIN, MEMBER or VIEWER; OWNER is refused with 422", example = "VIEWER")
        @NotNull WorkspaceRole role
) {
}
