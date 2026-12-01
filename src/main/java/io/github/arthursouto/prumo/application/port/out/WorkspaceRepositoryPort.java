package io.github.arthursouto.prumo.application.port.out;

import io.github.arthursouto.prumo.domain.model.activity.Activity;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceActivity;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

public interface WorkspaceRepositoryPort {

    Workspace save(Workspace workspace);

    Optional<Workspace> findById(UUID id);

    List<Workspace> findAllByMemberUserId(UUID userId);

    boolean existsBySlug(String slug);

    void deleteById(UUID id);

    /**
     * Takes someone out of a workspace, in one transaction:
     * <ol>
     *     <li>deletes that one membership row, whatever else changed in the workspace since it was read
     *     ({@link #save} never deletes members);</li>
     *     <li>unassigns every story of the workspace assigned to that person, in a single update;</li>
     *     <li>saves the history entry {@code historyOf} builds for each unassigned story.</li>
     * </ol>
     * Either all of it is saved or none of it. The user, their comments, history and evidence stay untouched.
     * Removing a membership that is already gone changes nothing.
     *
     * @return the ids of the stories that were unassigned
     */
    List<UUID> removeMember(UUID workspaceId, UUID userId, Function<UUID, Activity> historyOf);

    /**
     * Sets the role of one membership and records it in the workspace history, in one transaction:
     * <ol>
     *     <li>updates only that membership row, whatever else changed in the workspace since it was read
     *     ({@link #save} never updates members);</li>
     *     <li>saves {@code history}, the entry that describes the change.</li>
     * </ol>
     * Either both are saved or neither. A membership that is already gone changes nothing and leaves no entry.
     *
     * @return whether the membership existed and was changed
     */
    boolean changeRole(UUID workspaceId, UUID userId, WorkspaceRole role, WorkspaceActivity history);
}
