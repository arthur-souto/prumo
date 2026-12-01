package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import io.github.arthursouto.prumo.application.port.in.CreateInviteUseCase;
import io.github.arthursouto.prumo.application.port.in.ListInvitesUseCase;
import io.github.arthursouto.prumo.application.port.in.ListWorkspaceMembersUseCase;
import io.github.arthursouto.prumo.application.port.in.ReissueInviteUseCase;
import io.github.arthursouto.prumo.application.port.in.RevokeInviteUseCase;
import io.github.arthursouto.prumo.application.port.in.command.CreateInviteCommand;
import io.github.arthursouto.prumo.application.port.in.command.ListInvitesQuery;
import io.github.arthursouto.prumo.application.port.in.command.ListWorkspaceMembersQuery;
import io.github.arthursouto.prumo.application.port.in.command.ReissueInviteCommand;
import io.github.arthursouto.prumo.application.port.in.command.RevokeInviteCommand;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.api.MemberApi;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.CreateInviteRequest;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.InviteResponse;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.IssuedInviteResponse;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.MemberResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class MemberController implements MemberApi {

    private final ListWorkspaceMembersUseCase listMembers;
    private final CreateInviteUseCase createInvite;
    private final ListInvitesUseCase listInvites;
    private final ReissueInviteUseCase reissueInvite;
    private final RevokeInviteUseCase revokeInvite;

    public MemberController(ListWorkspaceMembersUseCase listMembers,
                            CreateInviteUseCase createInvite,
                            ListInvitesUseCase listInvites,
                            ReissueInviteUseCase reissueInvite,
                            RevokeInviteUseCase revokeInvite) {
        this.listMembers = listMembers;
        this.createInvite = createInvite;
        this.listInvites = listInvites;
        this.reissueInvite = reissueInvite;
        this.revokeInvite = revokeInvite;
    }

    @Override
    public List<MemberResponse> list(Authentication authentication, UUID workspaceId) {
        return listMembers.execute(new ListWorkspaceMembersQuery(userId(authentication), workspaceId))
                .stream()
                .map(MemberResponse::from)
                .toList();
    }

    @Override
    public ResponseEntity<IssuedInviteResponse> invite(Authentication authentication, UUID workspaceId, CreateInviteRequest request) {
        IssuedInviteResponse issued = IssuedInviteResponse.from(createInvite.execute(
                new CreateInviteCommand(userId(authentication), workspaceId, request.email(), request.role())));

        return ResponseEntity.status(HttpStatus.CREATED).body(issued);
    }

    @Override
    public List<InviteResponse> invites(Authentication authentication, UUID workspaceId) {
        return listInvites.execute(new ListInvitesQuery(userId(authentication), workspaceId)).stream()
                .map(InviteResponse::from)
                .toList();
    }

    @Override
    public IssuedInviteResponse reissue(Authentication authentication, UUID workspaceId, UUID inviteId) {
        return IssuedInviteResponse.from(reissueInvite.execute(new ReissueInviteCommand(userId(authentication), workspaceId, inviteId)));
    }

    @Override
    public ResponseEntity<Void> revoke(Authentication authentication, UUID workspaceId, UUID inviteId) {
        revokeInvite.execute(new RevokeInviteCommand(userId(authentication), workspaceId, inviteId));

        return ResponseEntity.noContent().build();
    }

    private static UUID userId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
