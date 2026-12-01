package io.github.arthursouto.prumo.application.port.out;

import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceInvite;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceMember;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Stores workspace invites.
 *
 * <p>The changes to an existing invite ({@link #accept}, {@link #revoke} and {@link #reissue}) are conditional: each one
 * only applies while the invite is still open (neither accepted nor revoked) and returns {@code false} when someone else
 * got there first. That is what keeps an invite single use when two requests race, instead of a read followed by a
 * blind write.</p>
 */
public interface WorkspaceInviteRepositoryPort {

    /** Inserts a new invite. An open invite for the same e-mail in the same workspace is a conflict. */
    WorkspaceInvite save(WorkspaceInvite invite);

    Optional<WorkspaceInvite> findById(UUID id);

    Optional<WorkspaceInvite> findByTokenHash(String tokenHash);

    /** The open invites of a workspace (expired ones included, so they can be renewed), newest first. */
    List<WorkspaceInvite> findOpenByWorkspaceId(UUID workspaceId);

    boolean existsOpenForEmail(UUID workspaceId, String email);

    /**
     * In one transaction: marks the invite as accepted, but only if it is still open, unexpired and still has the token
     * hash it was read with, and then adds the member. Returns {@code false}, changing nothing, when the invite was
     * accepted, revoked, renewed or expired in the meantime.
     *
     * @param accepted the invite after {@link WorkspaceInvite#accept}, carrying who accepted and when
     * @param member   the membership created by the workspace for that person
     */
    boolean accept(WorkspaceInvite accepted, WorkspaceMember member);

    /** Saves the revocation if the invite is still open. */
    boolean revoke(WorkspaceInvite revoked);

    /** Saves the new token hash and expiry if the invite is still open. */
    boolean reissue(WorkspaceInvite reissued);
}
