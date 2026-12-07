package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.out.CallerScopePort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.PermissionDeniedException;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;

import java.util.UUID;

/**
 * The authorization guard of every workspace use case. The workspace and the caller's role are read from the database
 * on every call, so a role change or a removal takes effect on the very next request; nothing is cached.
 */
public class WorkspaceAccess {

    private final WorkspaceRepositoryPort workspaceRepository;
    private final CallerScopePort callerScope;

    public WorkspaceAccess(WorkspaceRepositoryPort workspaceRepository, CallerScopePort callerScopePort) {
        this.workspaceRepository = workspaceRepository;
        this.callerScope = callerScopePort;
    }

    /** For the unit tests that build it by hand: a caller without a token, never read-only. */
    public WorkspaceAccess(WorkspaceRepositoryPort workspaceRepository) {
        this(workspaceRepository, () -> false);
    }

    /** For writes that do not belong to one workspace yet, such as creating one. */
    public void requireWritable() {
        if (callerScope.readOnly()) {
            throw new PermissionDeniedException("WRITE");
        }
    }

    /**
     * Loads the workspace for someone who must hold {@code permission} in it.
     * <ul>
     *     <li>not a member (or no such workspace): {@link ResourceNotFoundException}, so the workspace stays hidden;</li>
     *     <li>a member whose role lacks the permission: {@link PermissionDeniedException} (403, code
     *     {@code PERMISSION_DENIED}).</li>
     * </ul>
     * Call it before looking up the resource the action is about: a missing permission is then 403 even for a story,
     * sprint or comment that does not exist.
     */
    public Workspace require(UUID userId, UUID workspaceId, Permission permission) {
        Workspace workspace = member(userId, workspaceId);

        if (!workspace.can(userId, permission)) {
            throw new PermissionDeniedException(permission.name());
        }

        // the role allows it, so the token is what stops it: name WRITE, the scope it lacks, not the role's permission
        if (permission != Permission.VIEW && callerScope.readOnly()) {
            throw new PermissionDeniedException("WRITE");
        }

        return workspace;
    }

    /** Any member, whatever the role: the same as {@code require(..., Permission.VIEW)}. */
    public Workspace member(UUID userId, UUID workspaceId) {
        return workspaceRepository.findById(workspaceId)
                .filter(workspace -> workspace.hasMember(userId))
                .orElseThrow(() -> new ResourceNotFoundException("Workspace not found"));
    }

    /** Someone who manages the workspace: the same as {@code require(..., Permission.MANAGE_WORKSPACE)}. */
    public Workspace editor(UUID userId, UUID workspaceId) {
        return require(userId, workspaceId, Permission.MANAGE_WORKSPACE);
    }
}
