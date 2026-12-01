package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.github.arthursouto.prumo.application.port.in.result.InvitePreview;
import io.github.arthursouto.prumo.domain.model.workspace.InviteState;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "The little an invite link shows before login")
public record InvitePreviewResponse(
        String workspaceName,
        WorkspaceRole role,
        @Schema(description = "Null when the inviter's account no longer exists") String invitedByName,
        @Schema(description = "Only PENDING can be accepted") InviteState state,
        Instant expiresAt
) {

    public static InvitePreviewResponse from(InvitePreview preview) {
        return new InvitePreviewResponse(preview.workspaceName(), preview.role(), preview.invitedByName(), preview.state(), preview.expiresAt());
    }
}
