package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.command.ChangeMemberRoleCommand;
import io.github.arthursouto.prumo.application.port.in.command.LeaveWorkspaceCommand;
import io.github.arthursouto.prumo.application.port.in.command.RemoveWorkspaceMemberCommand;
import io.github.arthursouto.prumo.application.port.in.result.MemberView;
import io.github.arthursouto.prumo.application.port.out.RealtimePublisherPort;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.exceptions.ConflictException;
import io.github.arthursouto.prumo.domain.exceptions.ForbiddenException;
import io.github.arthursouto.prumo.domain.exceptions.PermissionDeniedException;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.activity.Activity;
import io.github.arthursouto.prumo.domain.model.activity.ActivityType;
import io.github.arthursouto.prumo.domain.model.user.User;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceActivity;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceActivityType;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceMember;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MemberServicesTest {

    @Mock
    private WorkspaceRepositoryPort workspaceRepository;

    private final UUID ownerId = UUID.randomUUID();
    private final UUID adminId = UUID.randomUUID();
    private final UUID memberId = UUID.randomUUID();
    private Workspace workspace;
    private RemoveWorkspaceMemberService remove;
    private LeaveWorkspaceService leave;
    private ChangeMemberRoleService changeRole;

    @Mock
    private UserRepositoryPort userRepository;

    @Mock
    private RealtimePublisherPort publisher;

    @BeforeEach
    void setUp() {
        workspace = Workspace.create("Acme", "acme", null, ownerId);
        workspace.addMember(adminId, WorkspaceRole.ADMIN, Instant.parse("2026-12-01T12:00:00Z"));
        workspace.addMember(memberId, WorkspaceRole.MEMBER, Instant.parse("2026-12-01T12:00:00Z"));
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));
        WorkspaceAccess access = new WorkspaceAccess(workspaceRepository);
        remove = new RemoveWorkspaceMemberService(access, workspaceRepository, publisher);
        leave = new LeaveWorkspaceService(access, workspaceRepository, publisher);
        changeRole = new ChangeMemberRoleService(access, workspaceRepository, userRepository);
    }

    @Test
    void anAdminRemovesAMember() {
        UUID storyId = UUID.randomUUID();

        remove.execute(new RemoveWorkspaceMemberCommand(adminId, workspace.getId(), memberId));

        ArgumentCaptor<Function<UUID, Activity>> history = ArgumentCaptor.captor();
        verify(workspaceRepository).removeMember(eq(workspace.getId()), eq(memberId), history.capture());
        Activity entry = history.getValue().apply(storyId);
        assertThat(entry.type()).isEqualTo(ActivityType.STORY_ASSIGNED);
        assertThat(entry.storyId()).isEqualTo(storyId);
        assertThat(entry.workspaceId()).isEqualTo(workspace.getId());
        assertThat(entry.actorId()).isEqualTo(adminId);
        assertThat(entry.fromValue()).isEqualTo(memberId.toString());
        assertThat(entry.toValue()).isNull();
        verify(publisher).close(workspace.getId(), memberId);
    }

    @Test
    void theLastAdminIsNotRemovedAndNoStoryIsUnassigned() {
        Workspace ownerless = Workspace.restore(workspace.getId(), "Acme", "acme", null, null, UUID.randomUUID(),
                new ArrayList<>(List.of(
                        WorkspaceMember.restore(UUID.randomUUID(), workspace.getId(), adminId, WorkspaceRole.ADMIN, Instant.EPOCH),
                        WorkspaceMember.restore(UUID.randomUUID(), workspace.getId(), memberId, WorkspaceRole.MEMBER, Instant.EPOCH))),
                Instant.EPOCH, Instant.EPOCH);
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(ownerless));

        assertThatThrownBy(() -> leave.execute(new LeaveWorkspaceCommand(adminId, workspace.getId())))
                .isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("code", Workspace.LAST_ADMIN);

        verify(workspaceRepository, never()).removeMember(any(), any(), any());
        verify(publisher, never()).close(any(), any());
    }

    @Test
    void aMemberCannotRemoveAnyone() {
        assertThatThrownBy(() -> remove.execute(new RemoveWorkspaceMemberCommand(memberId, workspace.getId(), adminId)))
                .isInstanceOf(ForbiddenException.class);

        verify(workspaceRepository, never()).removeMember(any(), any(), any());
    }

    @Test
    void someoneOutsideTheWorkspaceGetsNotFound() {
        assertThatThrownBy(() -> remove.execute(new RemoveWorkspaceMemberCommand(UUID.randomUUID(), workspace.getId(), memberId)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> leave.execute(new LeaveWorkspaceCommand(UUID.randomUUID(), workspace.getId())))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(workspaceRepository, never()).removeMember(any(), any(), any());
    }

    @Test
    void aTargetWhoIsNotAMemberIsNotFound() {
        assertThatThrownBy(() -> remove.execute(new RemoveWorkspaceMemberCommand(adminId, workspace.getId(), UUID.randomUUID())))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(workspaceRepository, never()).removeMember(any(), any(), any());
    }

    @Test
    void theOwnerCannotBeRemoved() {
        assertThatThrownBy(() -> remove.execute(new RemoveWorkspaceMemberCommand(adminId, workspace.getId(), ownerId)))
                .isInstanceOf(ForbiddenException.class);

        verify(workspaceRepository, never()).removeMember(any(), any(), any());
    }

    @Test
    void membersAndAdminsLeave() {
        leave.execute(new LeaveWorkspaceCommand(memberId, workspace.getId()));
        leave.execute(new LeaveWorkspaceCommand(adminId, workspace.getId()));

        verify(workspaceRepository).removeMember(eq(workspace.getId()), eq(memberId), any());
        verify(workspaceRepository).removeMember(eq(workspace.getId()), eq(adminId), any());
        verify(publisher).close(workspace.getId(), memberId);
        verify(publisher).close(workspace.getId(), adminId);
    }

    @Test
    void theOwnerCannotLeave() {
        assertThatThrownBy(() -> leave.execute(new LeaveWorkspaceCommand(ownerId, workspace.getId())))
                .isInstanceOf(ConflictException.class);

        verify(workspaceRepository, never()).removeMember(any(), any(), any());
    }

    @Test
    void anAdminChangesARoleAndOnlyThatMembershipIsUpdatedWithItsHistoryEntry() {
        when(userRepository.findById(memberId)).thenReturn(Optional.of(User.registerExternal("Zoe", "zoe@example.com", null)));
        when(workspaceRepository.changeRole(eq(workspace.getId()), eq(memberId), eq(WorkspaceRole.VIEWER), any())).thenReturn(true);

        MemberView view = changeRole.execute(new ChangeMemberRoleCommand(adminId, workspace.getId(), memberId, WorkspaceRole.VIEWER));

        assertThat(view.role()).isEqualTo(WorkspaceRole.VIEWER);
        assertThat(view.email()).isEqualTo("zoe@example.com");
        ArgumentCaptor<WorkspaceActivity> history = ArgumentCaptor.forClass(WorkspaceActivity.class);
        verify(workspaceRepository).changeRole(eq(workspace.getId()), eq(memberId), eq(WorkspaceRole.VIEWER), history.capture());
        assertThat(history.getValue()).extracting(WorkspaceActivity::workspaceId, WorkspaceActivity::actorId, WorkspaceActivity::targetUserId,
                        WorkspaceActivity::type, WorkspaceActivity::fromValue, WorkspaceActivity::toValue)
                .containsExactly(workspace.getId(), adminId, memberId, WorkspaceActivityType.MEMBER_ROLE_CHANGED, "MEMBER", "VIEWER");
        verify(workspaceRepository, never()).save(any());
    }

    @Test
    void aMemberWhoLeftMeanwhileIsNotFoundAndNothingIsRecorded() {
        when(workspaceRepository.changeRole(any(), any(), any(), any())).thenReturn(false);

        assertThatThrownBy(() -> changeRole.execute(new ChangeMemberRoleCommand(adminId, workspace.getId(), memberId, WorkspaceRole.VIEWER)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void theSameRoleWritesNothing() {
        when(userRepository.findById(memberId)).thenReturn(Optional.of(User.registerExternal("Zoe", "zoe@example.com", null)));

        changeRole.execute(new ChangeMemberRoleCommand(adminId, workspace.getId(), memberId, WorkspaceRole.MEMBER));

        verify(workspaceRepository, never()).changeRole(any(), any(), any(), any());
    }

    @Test
    void aMemberCannotChangeRolesAndAStrangerGetsNotFound() {
        assertThatThrownBy(() -> changeRole.execute(new ChangeMemberRoleCommand(memberId, workspace.getId(), memberId, WorkspaceRole.ADMIN)))
                .isInstanceOf(PermissionDeniedException.class);
        assertThatThrownBy(() -> changeRole.execute(new ChangeMemberRoleCommand(memberId, workspace.getId(), UUID.randomUUID(), WorkspaceRole.ADMIN)))
                .isInstanceOf(PermissionDeniedException.class);
        assertThatThrownBy(() -> changeRole.execute(new ChangeMemberRoleCommand(UUID.randomUUID(), workspace.getId(), memberId, WorkspaceRole.ADMIN)))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(workspaceRepository, never()).changeRole(any(), any(), any(), any());
    }

    @Test
    void refusedChangesWriteNothing() {
        assertThatThrownBy(() -> changeRole.execute(new ChangeMemberRoleCommand(adminId, workspace.getId(), ownerId, WorkspaceRole.ADMIN)))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> changeRole.execute(new ChangeMemberRoleCommand(adminId, workspace.getId(), memberId, WorkspaceRole.OWNER)))
                .isInstanceOf(BusinessRuleException.class);

        verify(workspaceRepository, never()).changeRole(any(), any(), any(), any());
    }
}
