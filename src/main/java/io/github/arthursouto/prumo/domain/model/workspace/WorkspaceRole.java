package io.github.arthursouto.prumo.domain.model.workspace;

import java.util.EnumSet;
import java.util.Set;

/**
 * A member's role in a workspace, and the single role-to-permission matrix of Prumo.
 * <ul>
 *     <li>{@code OWNER}: everything, including deleting the workspace. There is exactly one.</li>
 *     <li>{@code ADMIN}: everything but deleting the workspace.</li>
 *     <li>{@code MEMBER}: reads, comments and works on stories, but does not delete stories nor manage anything.</li>
 *     <li>{@code VIEWER}: read-only.</li>
 * </ul>
 */
public enum WorkspaceRole {
    OWNER(EnumSet.allOf(Permission.class)),
    ADMIN(EnumSet.complementOf(EnumSet.of(Permission.DELETE_WORKSPACE))),
    MEMBER(EnumSet.of(Permission.VIEW, Permission.COMMENT, Permission.EDIT_STORIES)),
    VIEWER(EnumSet.of(Permission.VIEW));

    private final Set<Permission> permissions;

    WorkspaceRole(Set<Permission> permissions) {
        this.permissions = permissions;
    }

    public boolean grants(Permission permission) {
        return permissions.contains(permission);
    }

    /** The permissions of this role, in declaration order. */
    public Set<Permission> permissions() {
        return EnumSet.copyOf(permissions);
    }
}
