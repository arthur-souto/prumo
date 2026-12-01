package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.command.LeaveWorkspaceCommand;
import io.github.arthursouto.prumo.application.port.in.command.RemoveWorkspaceMemberCommand;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.ConflictException;
import io.github.arthursouto.prumo.domain.exceptions.ForbiddenException;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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

    @BeforeEach
    void setUp() {
        workspace = Workspace.create("Acme", "acme", null, ownerId);
        workspace.addMember(adminId, WorkspaceRole.ADMIN, Instant.parse("2026-12-01T12:00:00Z"));
        workspace.addMember(memberId, WorkspaceRole.MEMBER, Instant.parse("2026-12-01T12:00:00Z"));
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));
        WorkspaceAccess access = new WorkspaceAccess(workspaceRepository);
        remove = new RemoveWorkspaceMemberService(access, workspaceRepository);
        leave = new LeaveWorkspaceService(access, workspaceRepository);
    }

    @Test
    void anAdminRemovesAMember() {
        remove.execute(new RemoveWorkspaceMemberCommand(adminId, workspace.getId(), memberId));

        verify(workspaceRepository).removeMember(workspace.getId(), memberId);
    }

    @Test
    void aMemberCannotRemoveAnyone() {
        assertThatThrownBy(() -> remove.execute(new RemoveWorkspaceMemberCommand(memberId, workspace.getId(), adminId)))
                .isInstanceOf(ForbiddenException.class);

        verify(workspaceRepository, never()).removeMember(any(), any());
    }

    @Test
    void someoneOutsideTheWorkspaceGetsNotFound() {
        assertThatThrownBy(() -> remove.execute(new RemoveWorkspaceMemberCommand(UUID.randomUUID(), workspace.getId(), memberId)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> leave.execute(new LeaveWorkspaceCommand(UUID.randomUUID(), workspace.getId())))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(workspaceRepository, never()).removeMember(any(), any());
    }

    @Test
    void aTargetWhoIsNotAMemberIsNotFound() {
        assertThatThrownBy(() -> remove.execute(new RemoveWorkspaceMemberCommand(adminId, workspace.getId(), UUID.randomUUID())))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(workspaceRepository, never()).removeMember(any(), any());
    }

    @Test
    void theOwnerCannotBeRemoved() {
        assertThatThrownBy(() -> remove.execute(new RemoveWorkspaceMemberCommand(adminId, workspace.getId(), ownerId)))
                .isInstanceOf(ForbiddenException.class);

        verify(workspaceRepository, never()).removeMember(any(), any());
    }

    @Test
    void membersAndAdminsLeave() {
        leave.execute(new LeaveWorkspaceCommand(memberId, workspace.getId()));
        leave.execute(new LeaveWorkspaceCommand(adminId, workspace.getId()));

        verify(workspaceRepository).removeMember(workspace.getId(), memberId);
        verify(workspaceRepository).removeMember(workspace.getId(), adminId);
    }

    @Test
    void theOwnerCannotLeave() {
        assertThatThrownBy(() -> leave.execute(new LeaveWorkspaceCommand(ownerId, workspace.getId())))
                .isInstanceOf(ConflictException.class);

        verify(workspaceRepository, never()).removeMember(any(), any());
    }
}
