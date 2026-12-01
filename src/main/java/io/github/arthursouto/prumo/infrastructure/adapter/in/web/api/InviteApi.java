package io.github.arthursouto.prumo.infrastructure.adapter.in.web.api;

import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.AcceptedInviteResponse;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.InvitePreviewResponse;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.InviteTokenRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@Tag(name = "Invites", description = "Opening and accepting an invite link. The token goes in the request body, never in the URL")
public interface InviteApi {

    @Operation(summary = "See an invite from its link",
            description = "Public. Shows the workspace name, role, who invited, state and expiry, whatever the state. "
                    + "Any unknown token is the same 404.")
    @PostMapping("/api/v1/public/invites/lookup")
    InvitePreviewResponse lookup(@Valid @RequestBody InviteTokenRequest request);

    @Operation(summary = "Accept an invite and join the workspace",
            description = "With the invite's role. Single use: of two simultaneous calls only one wins. Already a member: 200 with "
                    + "alreadyMember=true and nothing changes. 404 for an unknown token; 409 with code EXPIRED, REVOKED or ALREADY_USED; "
                    + "403 with code EMAIL_MISMATCH when the invite is for another e-mail.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/api/v1/invites/accept")
    AcceptedInviteResponse accept(
            @Parameter(hidden = true) Authentication authentication,
            @Valid @RequestBody InviteTokenRequest request
    );
}
