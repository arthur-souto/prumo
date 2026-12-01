package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "Who to invite and with which role")
public record CreateInviteRequest(
        @Schema(description = "Optional. When set, only the account with this e-mail can accept", example = "ada@example.com")
        @Email @Size(max = 255) String email,
        @Schema(description = "ADMIN, MEMBER or VIEWER; OWNER is refused with 422", example = "MEMBER")
        @NotNull WorkspaceRole role
) {

    public CreateInviteRequest {
        email = email == null ? null : email.strip();
    }
}
