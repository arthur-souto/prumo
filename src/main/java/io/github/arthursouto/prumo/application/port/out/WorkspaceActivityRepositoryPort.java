package io.github.arthursouto.prumo.application.port.out;

import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceActivity;

import java.util.List;
import java.util.UUID;

/**
 * The administrative history of a workspace (role changes), kept apart from the history of its stories. It is an
 * administrative record: only use cases that require {@code MANAGE_MEMBERS} read it.
 */
public interface WorkspaceActivityRepositoryPort {

    WorkspaceActivity save(WorkspaceActivity activity);

    /** Newest first, at most {@code limit} entries of one workspace. */
    List<WorkspaceActivity> findByWorkspaceId(UUID workspaceId, int limit);
}
