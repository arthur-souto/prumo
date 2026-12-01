package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.PermissionDeniedException;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkspaceAccessTest {

    @Mock
    private WorkspaceRepositoryPort workspaceRepository;

    @Mock
    private StoryRepositoryPort storyRepository;

    private final UUID ownerId = UUID.randomUUID();
    private final UUID viewerId = UUID.randomUUID();
    private Workspace workspace;
    private WorkspaceAccess access;

    @BeforeEach
    void setUp() {
        workspace = Workspace.create("Acme", "acme", null, ownerId);
        workspace.addMember(viewerId, WorkspaceRole.VIEWER, Instant.EPOCH);
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));
        access = new WorkspaceAccess(workspaceRepository);
    }

    @Test
    void aMemberWithThePermissionGetsTheWorkspace() {
        assertThat(access.require(viewerId, workspace.getId(), Permission.VIEW)).isSameAs(workspace);
        assertThat(access.require(ownerId, workspace.getId(), Permission.DELETE_WORKSPACE)).isSameAs(workspace);
        assertThat(access.member(viewerId, workspace.getId())).isSameAs(workspace);
    }

    @Test
    void aMissingPermissionIsDeniedWithItsName() {
        assertThatThrownBy(() -> access.require(viewerId, workspace.getId(), Permission.EDIT_STORIES))
                .isInstanceOfSatisfying(PermissionDeniedException.class, denied -> {
                    assertThat(denied.getCode()).isEqualTo("PERMISSION_DENIED");
                    assertThat(denied.getPermission()).isEqualTo("EDIT_STORIES");
                });
        assertThatThrownBy(() -> access.editor(viewerId, workspace.getId()))
                .isInstanceOfSatisfying(PermissionDeniedException.class,
                        denied -> assertThat(denied.getPermission()).isEqualTo("MANAGE_WORKSPACE"));
    }

    @Test
    void someoneOutsideTheWorkspaceGetsNotFoundWhateverThePermission() {
        UUID stranger = UUID.randomUUID();

        assertThatThrownBy(() -> access.require(stranger, workspace.getId(), Permission.VIEW)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> access.require(stranger, workspace.getId(), Permission.DELETE_WORKSPACE)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void thePermissionIsCheckedBeforeTheStoryIsLookedUp() {
        StoryLookup stories = new StoryLookup(access, storyRepository);

        assertThatThrownBy(() -> stories.require(viewerId, workspace.getId(), "PRU-404", Permission.EDIT_STORIES))
                .isInstanceOf(PermissionDeniedException.class);
        verify(storyRepository, never()).findByWorkspaceIdAndKey(any(), any());

        when(storyRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-404")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> stories.require(ownerId, workspace.getId(), "pru-404", Permission.EDIT_STORIES))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
