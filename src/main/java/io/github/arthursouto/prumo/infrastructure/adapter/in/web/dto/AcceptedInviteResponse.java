package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.github.arthursouto.prumo.application.port.in.result.AcceptedInvite;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "The workspace the caller now belongs to")
public record AcceptedInviteResponse(
        UUID workspaceId,
        @Schema(description = "The caller's role in it") WorkspaceRole role,
        @Schema(description = "True when the caller was already a member: nothing changed and the invite was not used") boolean alreadyMember
) {

    public static AcceptedInviteResponse from(AcceptedInvite accepted) {
        return new AcceptedInviteResponse(accepted.workspaceId(), accepted.role(), accepted.alreadyMember());
    }
}
