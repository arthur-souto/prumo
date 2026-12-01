package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.github.arthursouto.prumo.application.port.in.result.InviteView;
import io.github.arthursouto.prumo.domain.model.workspace.InviteState;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "An invite that was neither accepted nor revoked. Never carries the token")
public record InviteResponse(
        UUID id,
        @Schema(description = "Null when anyone with the link can accept") String email,
        WorkspaceRole role,
        @Schema(description = "PENDING or EXPIRED in this list") InviteState state,
        UUID invitedById,
        @Schema(description = "Null when the inviter's account no longer exists") String invitedByName,
        Instant createdAt,
        Instant expiresAt
) {

    public static InviteResponse from(InviteView view) {
        return new InviteResponse(view.id(), view.email(), view.role(), view.state(), view.invitedById(), view.invitedByName(),
                view.createdAt(), view.expiresAt());
    }
}
