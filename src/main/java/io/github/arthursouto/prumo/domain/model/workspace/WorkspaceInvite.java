package io.github.arthursouto.prumo.domain.model.workspace;

import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.exceptions.ConflictException;
import io.github.arthursouto.prumo.domain.exceptions.ForbiddenException;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

public final class WorkspaceInvite {

    private final UUID id;
    private final UUID workspaceId;
    private final String email;
    private final WorkspaceRole role;
    private String tokenHash;
    private final UUID invitedBy;
    private final Instant createdAt;
    private Instant expiresAt;
    private Instant acceptedAt;
    private UUID acceptedBy;
    private Instant revokedAt;

    private WorkspaceInvite(UUID id,
                            UUID workspaceId,
                            String email,
                            WorkspaceRole role,
                            String tokenHash,
                            UUID invitedBy,
                            Instant createdAt,
                            Instant expiresAt,
                            Instant acceptedAt,
                            UUID acceptedBy,
                            Instant revokedAt) {
        this.id = id;
        this.workspaceId = workspaceId;
        this.email = email;
        this.role = role;
        this.tokenHash = tokenHash;
        this.invitedBy = invitedBy;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.acceptedAt = acceptedAt;
        this.acceptedBy = acceptedBy;
        this.revokedAt = revokedAt;
    }

    public static WorkspaceInvite issue(UUID workspaceId,
                                        String email,
                                        WorkspaceRole role,
                                        String tokenHash,
                                        UUID invitedBy,
                                        Instant now,
                                        Instant expiresAt) {
        if (role == WorkspaceRole.OWNER) {
            throw new BusinessRuleException("An invite can only grant the ADMIN, MEMBER or VIEWER role");
        }

        return new WorkspaceInvite(UUID.randomUUID(), workspaceId, email, role, tokenHash, invitedBy,
                now, expiresAt, null, null, null);
    }

    public static WorkspaceInvite restore(UUID id,
                                          UUID workspaceId,
                                          String email,
                                          WorkspaceRole role,
                                          String tokenHash,
                                          UUID invitedBy,
                                          Instant createdAt,
                                          Instant expiresAt,
                                          Instant acceptedAt,
                                          UUID acceptedBy,
                                          Instant revokedAt) {
        return new WorkspaceInvite(id, workspaceId, email, role, tokenHash, invitedBy, createdAt, expiresAt,
                acceptedAt, acceptedBy, revokedAt);
    }

    public InviteState stateAt(Instant now) {
        if (acceptedAt != null) {
            return InviteState.ACCEPTED;
        }
        if (revokedAt != null) {
            return InviteState.REVOKED;
        }
        if (!now.isBefore(expiresAt)) {
            return InviteState.EXPIRED;
        }

        return InviteState.PENDING;
    }

    public boolean isOpen() {
        return acceptedAt == null && revokedAt == null;
    }

    public boolean admits(String userEmail) {
        return email == null || email.equalsIgnoreCase(userEmail);
    }

    public void accept(UUID userId, String userEmail, Instant now) {
        InviteState state = stateAt(now);

        if (state != InviteState.PENDING) {
            throw new ConflictException("The invite is " + state.name().toLowerCase(Locale.ROOT));
        }
        if (!admits(userEmail)) {
            throw new ForbiddenException("The invite is for another e-mail");
        }

        this.acceptedAt = now;
        this.acceptedBy = userId;
    }

    public void revoke(Instant now) {
        requireOpen();
        this.revokedAt = now;
    }

    public void reissue(String newTokenHash, Instant newExpiresAt) {
        requireOpen();
        this.tokenHash = newTokenHash;
        this.expiresAt = newExpiresAt;
    }

    private void requireOpen() {
        if (acceptedAt != null) {
            throw new ConflictException("The invite was already used");
        }
        if (revokedAt != null) {
            throw new ConflictException("The invite was revoked");
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getWorkspaceId() {
        return workspaceId;
    }

    public String getEmail() {
        return email;
    }

    public WorkspaceRole getRole() {
        return role;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public UUID getInvitedBy() {
        return invitedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getAcceptedAt() {
        return acceptedAt;
    }

    public UUID getAcceptedBy() {
        return acceptedBy;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }
}
