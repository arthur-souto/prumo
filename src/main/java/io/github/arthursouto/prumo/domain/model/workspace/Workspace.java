package io.github.arthursouto.prumo.domain.model.workspace;

import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.exceptions.ConflictException;
import io.github.arthursouto.prumo.domain.exceptions.ForbiddenException;
import io.github.arthursouto.prumo.domain.exceptions.PermissionDeniedException;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class Workspace {

    public static final String OWNER_PROTECTED = "OWNER_PROTECTED";
    public static final String OWNER_CANNOT_LEAVE = "OWNER_CANNOT_LEAVE";
    public static final String LAST_ADMIN = "LAST_ADMIN";

    private final UUID id;
    private String name;
    private final String slug;
    private String description;
    private String avatarUrl;
    private final UUID ownerId;
    private final List<WorkspaceMember> members;
    private final Instant createdAt;
    private Instant updatedAt;

    private Workspace(UUID id,
                       String name,
                       String slug,
                       String description,
                       String avatarUrl,
                       UUID ownerId,
                       List<WorkspaceMember> members,
                       Instant createdAt,
                       Instant updatedAt) {
        this.id = id;
        this.name = name;
        this.slug = slug;
        this.description = description;
        this.avatarUrl = avatarUrl;
        this.ownerId = ownerId;
        this.members = new ArrayList<>(members);
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static Workspace create(String name, String slug, String description, UUID ownerId) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        WorkspaceMember owner = WorkspaceMember.join(id, ownerId, WorkspaceRole.OWNER, now);

        return new Workspace(
                id,
                name,
                slug,
                description,
                null,
                ownerId,
                List.of(owner),
                now,
                now
        );
    }

    public static Workspace restore(UUID id,
                                    String name,
                                    String slug,
                                    String description,
                                    String avatarUrl,
                                    UUID ownerId,
                                    List<WorkspaceMember> members,
                                    Instant createdAt,
                                    Instant updatedAt) {
        return new Workspace(
                id,
                name,
                slug,
                description,
                avatarUrl,
                ownerId,
                members,
                createdAt,
                updatedAt
        );
    }

    public void update(String name, String description) {
        this.name = name;
        this.description = description;
        this.updatedAt = Instant.now();
    }

    public void changeAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
        this.updatedAt = Instant.now();
    }

    public WorkspaceMember addMember(UUID userId, WorkspaceRole role, Instant joinedAt) {
        if (role == WorkspaceRole.OWNER) {
            throw new BusinessRuleException("A workspace has a single owner");
        }
        if (hasMember(userId)) {
            throw new ConflictException("Already a member of this workspace");
        }

        WorkspaceMember member = WorkspaceMember.join(id, userId, role, joinedAt);
        members.add(member);

        return member;
    }

    public WorkspaceMember removeMember(UUID actorId, UUID targetId) {
        if (actorId.equals(targetId)) {
            return leave(actorId);
        }
        if (!can(actorId, Permission.MANAGE_MEMBERS)) {
            throw new PermissionDeniedException(Permission.MANAGE_MEMBERS.name());
        }

        WorkspaceMember target = memberOf(targetId);
        if (target.getRole() == WorkspaceRole.OWNER) {
            throw new ForbiddenException(OWNER_PROTECTED, "The owner of the workspace cannot be removed");
        }

        return detach(target);
    }

    public WorkspaceMember leave(UUID userId) {
        WorkspaceMember member = memberOf(userId);
        if (member.getRole() == WorkspaceRole.OWNER) {
            throw new ConflictException(OWNER_CANNOT_LEAVE,
                    "The owner cannot leave the workspace, because ownership cannot be transferred yet. Delete the workspace instead");
        }

        return detach(member);
    }

    public RoleChange changeRole(UUID actorId, UUID targetId, WorkspaceRole role) {
        if (!can(actorId, Permission.MANAGE_MEMBERS)) {
            throw new PermissionDeniedException(Permission.MANAGE_MEMBERS.name());
        }

        WorkspaceMember target = memberOf(targetId);
        if (target.getRole() == WorkspaceRole.OWNER) {
            throw new ForbiddenException(OWNER_PROTECTED, "The role of the owner of the workspace cannot be changed");
        }
        if (role == WorkspaceRole.OWNER) {
            throw new BusinessRuleException("A workspace has a single owner");
        }

        RoleChange change = new RoleChange(targetId, target.getRole(), role);
        if (!change.changed()) {
            return change;
        }
        if (isAdmin(target.getRole()) && !isAdmin(role)) {
            requireAnotherAdmin(target);
        }

        target.changeRole(role);

        return change;
    }

    private WorkspaceMember detach(WorkspaceMember member) {
        requireAnotherAdmin(member);
        members.remove(member);

        return member;
    }

    private void requireAnotherAdmin(WorkspaceMember member) {
        boolean adminRemains = members.stream()
                .filter(other -> !other.getUserId().equals(member.getUserId()))
                .anyMatch(other -> isAdmin(other.getRole()));
        if (!adminRemains) {
            throw new ConflictException(LAST_ADMIN,
                    "The workspace needs at least one owner or admin, so its last one cannot leave, be removed or lose the role");
        }
    }

    private WorkspaceMember memberOf(UUID userId) {
        return members.stream()
                .filter(member -> member.getUserId().equals(userId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Member not found"));
    }

    private static boolean isAdmin(WorkspaceRole role) {
        return role.grants(Permission.MANAGE_MEMBERS);
    }

    public boolean can(UUID userId, Permission permission) {
        return roleOf(userId).filter(role -> role.grants(permission)).isPresent();
    }

    public Set<Permission> permissionsOf(UUID userId) {
        return roleOf(userId).map(WorkspaceRole::permissions).orElseGet(Set::of);
    }

    public boolean canEdit(UUID userId) {
        return can(userId, Permission.MANAGE_WORKSPACE);
    }

    public boolean canDelete(UUID userId) {
        return can(userId, Permission.DELETE_WORKSPACE);
    }

    public Optional<WorkspaceRole> roleOf(UUID userId) {
        return members.stream()
                .filter(member -> member.getUserId().equals(userId))
                .map(WorkspaceMember::getRole)
                .findFirst();
    }

    public boolean hasMember(UUID userId) {
        return roleOf(userId).isPresent();
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getSlug() {
        return slug;
    }

    public String getDescription() {
        return description;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public List<WorkspaceMember> getMembers() {
        return List.copyOf(members);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
