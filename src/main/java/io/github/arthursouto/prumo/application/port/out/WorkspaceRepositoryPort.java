package io.github.arthursouto.prumo.application.port.out;

import io.github.arthursouto.prumo.domain.model.workspace.Workspace;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkspaceRepositoryPort {

    Workspace save(Workspace workspace);

    Optional<Workspace> findById(UUID id);

    List<Workspace> findAllByMemberUserId(UUID userId);

    boolean existsBySlug(String slug);

    void deleteById(UUID id);

    /**
     * Deletes one membership: only that row, whatever else changed in the workspace since it was read. {@link #save}
     * never deletes members, so a member taken out of the aggregate must be removed here. Removing a membership that
     * is already gone changes nothing. The user, and what they wrote in the workspace, stay.
     */
    void removeMember(UUID workspaceId, UUID userId);
}
