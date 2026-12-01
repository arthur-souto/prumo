package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import io.github.arthursouto.prumo.application.port.in.ChangeMemberRoleUseCase;
import io.github.arthursouto.prumo.application.port.in.CreateInviteUseCase;
import io.github.arthursouto.prumo.application.port.in.LeaveWorkspaceUseCase;
import io.github.arthursouto.prumo.application.port.in.ListInvitesUseCase;
import io.github.arthursouto.prumo.application.port.in.ListWorkspaceMembersUseCase;
import io.github.arthursouto.prumo.application.port.in.ReissueInviteUseCase;
import io.github.arthursouto.prumo.application.port.in.RemoveWorkspaceMemberUseCase;
import io.github.arthursouto.prumo.application.port.in.RevokeInviteUseCase;
import io.github.arthursouto.prumo.application.port.in.command.ChangeMemberRoleCommand;
import io.github.arthursouto.prumo.application.port.in.command.CreateInviteCommand;
import io.github.arthursouto.prumo.application.port.in.command.LeaveWorkspaceCommand;
import io.github.arthursouto.prumo.application.port.in.command.ListInvitesQuery;
import io.github.arthursouto.prumo.application.port.in.command.ListWorkspaceMembersQuery;
import io.github.arthursouto.prumo.application.port.in.command.ReissueInviteCommand;
import io.github.arthursouto.prumo.application.port.in.command.RemoveWorkspaceMemberCommand;
import io.github.arthursouto.prumo.application.port.in.command.RevokeInviteCommand;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.api.MemberApi;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.ChangeMemberRoleRequest;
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
    private final RemoveWorkspaceMemberUseCase removeMember;
    private final LeaveWorkspaceUseCase leaveWorkspace;
    private final ChangeMemberRoleUseCase changeRole;

    public MemberController(ListWorkspaceMembersUseCase listMembers,
                            CreateInviteUseCase createInvite,
                            ListInvitesUseCase listInvites,
                            ReissueInviteUseCase reissueInvite,
                            RevokeInviteUseCase revokeInvite,
                            RemoveWorkspaceMemberUseCase removeMember,
                            LeaveWorkspaceUseCase leaveWorkspace,
                            ChangeMemberRoleUseCase changeRole) {
        this.listMembers = listMembers;
        this.createInvite = createInvite;
        this.listInvites = listInvites;
        this.reissueInvite = reissueInvite;
        this.revokeInvite = revokeInvite;
        this.removeMember = removeMember;
        this.leaveWorkspace = leaveWorkspace;
        this.changeRole = changeRole;
    }

    @Override
    public List<MemberResponse> list(Authentication authentication, UUID workspaceId) {
        return listMembers.execute(new ListWorkspaceMembersQuery(userId(authentication), workspaceId))
                .stream()
                .map(MemberResponse::from)
                .toList();
    }

    @Override
    public ResponseEntity<Void> leave(Authentication authentication, UUID workspaceId) {
        leaveWorkspace.execute(new LeaveWorkspaceCommand(userId(authentication), workspaceId));
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<Void> remove(Authentication authentication, UUID workspaceId, UUID userId) {
        removeMember.execute(new RemoveWorkspaceMemberCommand(userId(authentication), workspaceId, userId));
        return ResponseEntity.noContent().build();
    }

    @Override
    public MemberResponse changeRole(Authentication authentication, UUID workspaceId, UUID userId, ChangeMemberRoleRequest request) {
        return MemberResponse.from(changeRole.execute(new ChangeMemberRoleCommand(userId(authentication), workspaceId, userId, request.role())));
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
