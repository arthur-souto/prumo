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
import io.github.arthursouto.prumo.application.port.in.result.InviteView;
import io.github.arthursouto.prumo.application.port.in.result.IssuedInvite;
import io.github.arthursouto.prumo.application.port.in.result.MemberView;
import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.exceptions.ConflictException;
import io.github.arthursouto.prumo.domain.exceptions.ForbiddenException;
import io.github.arthursouto.prumo.domain.exceptions.PermissionDeniedException;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.workspace.InviteState;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class MemberControllerTest {

    @Mock
    private ListWorkspaceMembersUseCase listMembers;

    @Mock
    private CreateInviteUseCase createInvite;

    @Mock
    private ListInvitesUseCase listInvites;

    @Mock
    private ReissueInviteUseCase reissueInvite;

    @Mock
    private RevokeInviteUseCase revokeInvite;

    @Mock
    private RemoveWorkspaceMemberUseCase removeMember;

    @Mock
    private LeaveWorkspaceUseCase leaveWorkspace;

    @Mock
    private ChangeMemberRoleUseCase changeRole;

    private MockMvc mockMvc;
    private final UUID userId = UUID.randomUUID();
    private final UUID workspaceId = UUID.randomUUID();
    private final InviteView view = new InviteView(UUID.randomUUID(), "ada@example.com", WorkspaceRole.MEMBER, InviteState.PENDING,
            userId, "Admin", Instant.parse("2026-12-01T12:00:00Z"), Instant.parse("2026-12-08T12:00:00Z"));

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new MemberController(listMembers, createInvite, listInvites, reissueInvite, revokeInvite, removeMember, leaveWorkspace, changeRole))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private UsernamePasswordAuthenticationToken principal() {
        return new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    private String invites() {
        return "/api/v1/workspaces/" + workspaceId + "/members/invites";
    }

    @Test
    void inviteReturnsCreatedWithTheTokenOnce() throws Exception {
        when(createInvite.execute(new CreateInviteCommand(userId, workspaceId, "ada@example.com", WorkspaceRole.MEMBER)))
                .thenReturn(new IssuedInvite(view, "plain-token"));

        mockMvc.perform(post(invites()).principal(principal()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ada@example.com\",\"role\":\"MEMBER\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value("plain-token"))
                .andExpect(jsonPath("$.invite.id").value(view.id().toString()))
                .andExpect(jsonPath("$.invite.email").value("ada@example.com"))
                .andExpect(jsonPath("$.invite.state").value("PENDING"))
                .andExpect(jsonPath("$.invite.invitedByName").value("Admin"))
                .andExpect(jsonPath("$.invite.tokenHash").doesNotExist());
    }

    @Test
    void spacesAroundTheEmailDoNotFailTheValidation() throws Exception {
        when(createInvite.execute(new CreateInviteCommand(userId, workspaceId, "Ada@Example.com", WorkspaceRole.ADMIN)))
                .thenReturn(new IssuedInvite(view, "plain-token"));

        mockMvc.perform(post(invites()).principal(principal()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"  Ada@Example.com \",\"role\":\"ADMIN\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void inviteValidatesTheEmailAndRequiresARole() throws Exception {
        mockMvc.perform(post(invites()).principal(principal()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(2));

        mockMvc.perform(post(invites()).principal(principal()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"SUPERUSER\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(createInvite);
    }

    @Test
    void inviteMapsTheRulesToStatusCodes() throws Exception {
        when(createInvite.execute(any())).thenThrow(new ForbiddenException("Only owners and admins can do this"))
                .thenThrow(new ConflictException("This e-mail already has an open invite in the workspace"))
                .thenThrow(new BusinessRuleException("An invite can only grant the ADMIN or MEMBER role"));

        for (int expected : new int[]{403, 409, 422}) {
            mockMvc.perform(post(invites()).principal(principal()).contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MEMBER\"}"))
                    .andExpect(status().is(expected));
        }
    }

    @Test
    void listReissueAndRevoke() throws Exception {
        when(listInvites.execute(new ListInvitesQuery(userId, workspaceId))).thenReturn(List.of(view));
        when(reissueInvite.execute(new ReissueInviteCommand(userId, workspaceId, view.id()))).thenReturn(new IssuedInvite(view, "new-token"));

        mockMvc.perform(get(invites()).principal(principal()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(view.id().toString()))
                .andExpect(jsonPath("$[0].token").doesNotExist());
        mockMvc.perform(post(invites() + "/" + view.id() + "/reissue").principal(principal()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("new-token"));
        mockMvc.perform(delete(invites() + "/" + view.id()).principal(principal()))
                .andExpect(status().isNoContent());

        verify(revokeInvite).execute(new RevokeInviteCommand(userId, workspaceId, view.id()));
    }

    @Test
    void revokingAClosedInviteIsAConflictAndAMemberIsForbidden() throws Exception {
        doThrow(new ConflictException("The invite was revoked")).when(revokeInvite).execute(new RevokeInviteCommand(userId, workspaceId, view.id()));
        when(listInvites.execute(any())).thenThrow(new ForbiddenException("Only owners and admins can do this"));

        mockMvc.perform(delete(invites() + "/" + view.id()).principal(principal())).andExpect(status().isConflict());
        mockMvc.perform(get(invites()).principal(principal())).andExpect(status().isForbidden());
    }

    private String members() {
        return "/api/v1/workspaces/" + workspaceId + "/members";
    }

    @Test
    void listShowsTheEmailAndTheJoinDate() throws Exception {
        MemberView ada = new MemberView(userId, "Ada", null, WorkspaceRole.ADMIN, "ada@example.com", Instant.parse("2026-11-20T10:00:00Z"));
        when(listMembers.execute(new ListWorkspaceMembersQuery(userId, workspaceId))).thenReturn(List.of(ada));

        mockMvc.perform(get(members()).principal(principal()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(userId.toString()))
                .andExpect(jsonPath("$[0].role").value("ADMIN"))
                .andExpect(jsonPath("$[0].email").value("ada@example.com"))
                .andExpect(jsonPath("$[0].joinedAt").value("2026-11-20T10:00:00Z"));
    }

    @Test
    void removeAndLeaveAnswerNoContent() throws Exception {
        UUID memberId = UUID.randomUUID();

        mockMvc.perform(delete(members() + "/" + memberId).principal(principal())).andExpect(status().isNoContent());
        mockMvc.perform(delete(members() + "/me").principal(principal())).andExpect(status().isNoContent());

        verify(removeMember).execute(new RemoveWorkspaceMemberCommand(userId, workspaceId, memberId));
        verify(leaveWorkspace).execute(new LeaveWorkspaceCommand(userId, workspaceId));
    }

    @Test
    void removeMapsTheRulesToStatusCodesWithAStableCode() throws Exception {
        UUID memberId = UUID.randomUUID();
        doThrow(new ForbiddenException("Only owners and admins can remove members"))
                .doThrow(new ForbiddenException(Workspace.OWNER_PROTECTED, "The owner of the workspace cannot be removed"))
                .doThrow(new ResourceNotFoundException("Member not found"))
                .doThrow(new ConflictException(Workspace.LAST_ADMIN, "The workspace needs at least one owner or admin"))
                .when(removeMember).execute(new RemoveWorkspaceMemberCommand(userId, workspaceId, memberId));

        mockMvc.perform(delete(members() + "/" + memberId).principal(principal()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").doesNotExist());
        mockMvc.perform(delete(members() + "/" + memberId).principal(principal()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OWNER_PROTECTED"));
        mockMvc.perform(delete(members() + "/" + memberId).principal(principal())).andExpect(status().isNotFound());
        mockMvc.perform(delete(members() + "/" + memberId).principal(principal()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_ADMIN"));
    }

    @Test
    void leavingAsTheOwnerIsAConflictThatSaysWhy() throws Exception {
        doThrow(new ConflictException(Workspace.OWNER_CANNOT_LEAVE, "The owner cannot leave the workspace"))
                .when(leaveWorkspace).execute(new LeaveWorkspaceCommand(userId, workspaceId));

        mockMvc.perform(delete(members() + "/me").principal(principal()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OWNER_CANNOT_LEAVE"))
                .andExpect(jsonPath("$.detail").value("The owner cannot leave the workspace"));
    }

    @Test
    void anIdThatIsNotAUuidIsABadRequest() throws Exception {
        mockMvc.perform(delete(members() + "/not-a-uuid").principal(principal())).andExpect(status().isBadRequest());

        verifyNoInteractions(removeMember);
    }

    @Test
    void changingARoleAnswersTheMemberWithTheNewRole() throws Exception {
        UUID memberId = UUID.randomUUID();
        when(changeRole.execute(new ChangeMemberRoleCommand(userId, workspaceId, memberId, WorkspaceRole.VIEWER)))
                .thenReturn(new MemberView(memberId, "Zoe", null, WorkspaceRole.VIEWER, "zoe@example.com", Instant.parse("2026-12-01T12:00:00Z")));

        mockMvc.perform(put(members() + "/" + memberId + "/role").principal(principal())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"VIEWER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(memberId.toString()))
                .andExpect(jsonPath("$.role").value("VIEWER"));
    }

    @Test
    void aRoleChangeNeedsAKnownRole() throws Exception {
        UUID memberId = UUID.randomUUID();

        mockMvc.perform(put(members() + "/" + memberId + "/role").principal(principal())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put(members() + "/" + memberId + "/role").principal(principal())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"SUPERUSER\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(changeRole);
    }

    @Test
    void aMissingPermissionIsAForbiddenWithAStableCodeAndThePermission() throws Exception {
        when(changeRole.execute(any())).thenThrow(new PermissionDeniedException("MANAGE_MEMBERS"));

        mockMvc.perform(put(members() + "/" + UUID.randomUUID() + "/role").principal(principal())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"))
                .andExpect(jsonPath("$.permission").value("MANAGE_MEMBERS"))
                .andExpect(jsonPath("$.detail").value("Your role in this workspace does not have the MANAGE_MEMBERS permission"));
    }

    @Test
    void roleChangeRulesMapToTheirStatusCodes() throws Exception {
        when(changeRole.execute(any()))
                .thenThrow(new ForbiddenException(Workspace.OWNER_PROTECTED, "The role of the owner of the workspace cannot be changed"))
                .thenThrow(new ConflictException(Workspace.LAST_ADMIN, "The workspace needs at least one owner or admin"))
                .thenThrow(new BusinessRuleException("A workspace has a single owner"));
        String path = members() + "/" + UUID.randomUUID() + "/role";

        mockMvc.perform(put(path).principal(principal()).contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MEMBER\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OWNER_PROTECTED"))
                .andExpect(jsonPath("$.permission").doesNotExist());
        mockMvc.perform(put(path).principal(principal()).contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MEMBER\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_ADMIN"));
        mockMvc.perform(put(path).principal(principal()).contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"OWNER\"}"))
                .andExpect(status().isUnprocessableEntity());
    }
}
