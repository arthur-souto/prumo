package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.command.CreateWorkspaceCommand;
import io.github.arthursouto.prumo.application.port.in.command.DeleteWorkspaceCommand;
import io.github.arthursouto.prumo.application.port.in.command.LeaveWorkspaceCommand;
import io.github.arthursouto.prumo.application.port.in.command.RemoveWorkspaceMemberCommand;
import io.github.arthursouto.prumo.application.port.in.command.UpdateWorkspaceCommand;
import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.PermissionDeniedException;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A read-only caller changes nothing, even as the owner: these are the writes that need no write permission. */
class ReadOnlyCallerTest {

    private final UUID owner = UUID.randomUUID();
    private final UUID member = UUID.randomUUID();
    private final WorkspaceRepositoryPort repository = mock(WorkspaceRepositoryPort.class);
    private final WorkspaceAccess access = new WorkspaceAccess(repository, () -> true);

    @Test
    void cannotCreateChangeDeleteOrLeaveAWorkspaceNorRemoveAMember() {
        Workspace workspace = Workspace.create("Acme", "acme", null, owner);
        workspace.addMember(member, WorkspaceRole.MEMBER, Instant.now());
        when(repository.findById(workspace.getId())).thenReturn(Optional.of(workspace));
        Presences presences = mock(Presences.class);
        UUID id = workspace.getId();

        List<ThrowingCallable> writes = List.of(
                () -> new CreateWorkspaceService(access, repository)
                        .execute(new CreateWorkspaceCommand(owner, "Another", null)),
                () -> new UpdateWorkspaceService(access, repository)
                        .execute(new UpdateWorkspaceCommand(owner, id, "Renamed", null)),
                () -> new DeleteWorkspaceService(access, repository, mock(EvidenceRepositoryPort.class),
                        mock(EvidenceStoragePort.class), mock(AvatarImages.class))
                        .execute(new DeleteWorkspaceCommand(owner, id)),
                () -> new LeaveWorkspaceService(access, repository, presences, TestEvents.silent())
                        .execute(new LeaveWorkspaceCommand(member, id)),
                () -> new RemoveWorkspaceMemberService(access, repository, presences, TestEvents.silent())
                        .execute(new RemoveWorkspaceMemberCommand(owner, id, member))
        );

        writes.forEach(write -> assertThatThrownBy(write).isInstanceOf(PermissionDeniedException.class));

        verify(repository, never()).save(any());
        verify(repository, never()).deleteById(any());
    }
}
