package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.command.ListWorkspaceActivityQuery;
import io.github.arthursouto.prumo.application.port.in.result.WorkspaceActivityView;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceActivityRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.PermissionDeniedException;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.user.User;
import io.github.arthursouto.prumo.domain.model.workspace.RoleChange;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceActivity;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ListWorkspaceActivityServiceTest {

    @Mock
    private WorkspaceRepositoryPort workspaceRepository;

    @Mock
    private WorkspaceActivityRepositoryPort activityRepository;

    @Mock
    private UserRepositoryPort userRepository;

    private final UUID ownerId = UUID.randomUUID();
    private final UUID adminId = UUID.randomUUID();
    private final UUID memberId = UUID.randomUUID();
    private final UUID viewerId = UUID.randomUUID();
    private Workspace workspace;
    private ListWorkspaceActivityService service;

    @BeforeEach
    void setUp() {
        workspace = Workspace.create("Acme", "acme", null, ownerId);
        Instant joined = Instant.parse("2026-12-01T12:00:00Z");
        workspace.addMember(adminId, WorkspaceRole.ADMIN, joined);
        workspace.addMember(memberId, WorkspaceRole.MEMBER, joined);
        workspace.addMember(viewerId, WorkspaceRole.VIEWER, joined);
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));
        service = new ListWorkspaceActivityService(new WorkspaceAccess(workspaceRepository), activityRepository, userRepository);
    }

    @Test
    void anAdminReadsTheHistoryWithNamesResolvedAndAGoneUserAsNull() {
        UUID goneId = UUID.randomUUID();
        WorkspaceActivity demoted = WorkspaceActivity.roleChanged(workspace.getId(), adminId, new RoleChange(memberId, WorkspaceRole.MEMBER, WorkspaceRole.VIEWER));
        WorkspaceActivity byGone = WorkspaceActivity.roleChanged(workspace.getId(), goneId, new RoleChange(adminId, WorkspaceRole.MEMBER, WorkspaceRole.ADMIN));
        User admin = User.registerExternal("Ana", "ana@example.com", null);
        User member = User.registerExternal("Zoe", "zoe@example.com", null);
        when(activityRepository.findByWorkspaceId(workspace.getId(), ListWorkspaceActivityService.LIMIT)).thenReturn(List.of(demoted, byGone));
        when(userRepository.findById(adminId)).thenReturn(Optional.of(admin));
        when(userRepository.findById(memberId)).thenReturn(Optional.of(member));
        when(userRepository.findById(goneId)).thenReturn(Optional.empty());

        List<WorkspaceActivityView> history = service.execute(new ListWorkspaceActivityQuery(adminId, workspace.getId()));

        assertThat(history).extracting(WorkspaceActivityView::actorName, WorkspaceActivityView::targetName)
                .containsExactly(tuple("Ana", "Zoe"), tuple(null, "Ana"));
        verify(userRepository).findById(adminId);
    }

    @Test
    void theOwnerReadsItToo() {
        when(activityRepository.findByWorkspaceId(workspace.getId(), ListWorkspaceActivityService.LIMIT)).thenReturn(List.of());

        assertThat(service.execute(new ListWorkspaceActivityQuery(ownerId, workspace.getId()))).isEmpty();
    }

    @Test
    void membersAndViewersAreRefusedBeforeTheHistoryIsReadAndStrangersDoNotSeeTheWorkspace() {
        assertThatThrownBy(() -> service.execute(new ListWorkspaceActivityQuery(memberId, workspace.getId())))
                .isInstanceOf(PermissionDeniedException.class);
        assertThatThrownBy(() -> service.execute(new ListWorkspaceActivityQuery(viewerId, workspace.getId())))
                .isInstanceOf(PermissionDeniedException.class);
        assertThatThrownBy(() -> service.execute(new ListWorkspaceActivityQuery(UUID.randomUUID(), workspace.getId())))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(activityRepository, never()).findByWorkspaceId(any(), anyInt());
    }
}
