package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.PermissionDeniedException;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkspaceAccessScopeTest {

    private static final UUID USER = UUID.randomUUID();
    private static final UUID WORKSPACE = UUID.randomUUID();

    @Mock
    private WorkspaceRepositoryPort repository;

    @Mock
    private Workspace workspace;

    @Test
    void aReadOnlyTokenStillReads() {
        when(repository.findById(WORKSPACE)).thenReturn(Optional.of(workspace));
        when(workspace.hasMember(USER)).thenReturn(true);
        when(workspace.can(USER, Permission.VIEW)).thenReturn(true);

        assertThat(new WorkspaceAccess(repository, () -> true).require(USER, WORKSPACE, Permission.VIEW)).isSameAs(workspace);
    }

    @Test
    void aReadOnlyTokenCannotEditEvenWhenTheRoleCan() {
        when(repository.findById(WORKSPACE)).thenReturn(Optional.of(workspace));
        when(workspace.hasMember(USER)).thenReturn(true);
        when(workspace.can(USER, Permission.EDIT_STORIES)).thenReturn(true);

        assertThatThrownBy(() -> new WorkspaceAccess(repository, () -> true).require(USER, WORKSPACE, Permission.EDIT_STORIES))
                .isInstanceOf(PermissionDeniedException.class)
                .extracting("permission").isEqualTo("WRITE");
    }

    @Test
    void aRoleWithoutThePermissionIsNamedEvenWhenTheTokenIsReadOnlyToo() {
        when(repository.findById(WORKSPACE)).thenReturn(Optional.of(workspace));
        when(workspace.hasMember(USER)).thenReturn(true);
        when(workspace.can(USER, Permission.EDIT_STORIES)).thenReturn(false);

        assertThatThrownBy(() -> new WorkspaceAccess(repository, () -> true).require(USER, WORKSPACE, Permission.EDIT_STORIES))
                .isInstanceOf(PermissionDeniedException.class)
                .extracting("permission").isEqualTo("EDIT_STORIES");
    }

    @Test
    void aReadOnlyTokenCannotCreateWorkspaces() {
        assertThatThrownBy(() -> new WorkspaceAccess(repository, () -> true).requireWritable())
                .isInstanceOf(PermissionDeniedException.class);
    }
}
