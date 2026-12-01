package io.github.arthursouto.prumo.infrastructure.adapter.in.web.api;

import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.CreateInviteRequest;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.InviteResponse;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.IssuedInviteResponse;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.MemberResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.List;
import java.util.UUID;

@Tag(name = "Members", description = "People who belong to a workspace, and the invites to join it. Invites are managed by owners and admins only")
@RequestMapping("/api/v1/workspaces/{workspaceId}/members")
public interface MemberApi {

    @Operation(summary = "List the members of a workspace", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping
    List<MemberResponse> list(
            @Parameter(hidden = true) Authentication authentication,
            @PathVariable UUID workspaceId
    );

    @Operation(summary = "Invite someone to the workspace",
            description = "Returns the token of the link once; only its hash is stored. The link is valid for app.invites.ttl (7 days by default) "
                    + "and works once. 403 for a member, 409 when the e-mail already belongs to a member or has an open invite, 422 for OWNER.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/invites")
    ResponseEntity<IssuedInviteResponse> invite(
            @Parameter(hidden = true) Authentication authentication,
            @PathVariable UUID workspaceId,
            @Valid @RequestBody CreateInviteRequest request
    );

    @Operation(summary = "List the open invites",
            description = "Neither accepted nor revoked, newest first; expired ones included so they can be renewed. Owners and admins only.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/invites")
    List<InviteResponse> invites(
            @Parameter(hidden = true) Authentication authentication,
            @PathVariable UUID workspaceId
    );

    @Operation(summary = "Generate a new link for an invite",
            description = "The previous link stops working and the validity starts again. Returns the new token once. 409 if it was accepted or revoked.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/invites/{inviteId}/reissue")
    IssuedInviteResponse reissue(
            @Parameter(hidden = true) Authentication authentication,
            @PathVariable UUID workspaceId,
            @PathVariable UUID inviteId
    );

    @Operation(summary = "Revoke an invite", description = "Its link stops working. 409 if it was already accepted or revoked.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @DeleteMapping("/invites/{inviteId}")
    ResponseEntity<Void> revoke(
            @Parameter(hidden = true) Authentication authentication,
            @PathVariable UUID workspaceId,
            @PathVariable UUID inviteId
    );
}
