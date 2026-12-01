package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.mapper;

import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceInvite;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity.WorkspaceInviteEntity;

public final class WorkspaceInviteMapper {

    private WorkspaceInviteMapper() {
    }

    public static WorkspaceInviteEntity toEntity(WorkspaceInvite invite) {
        WorkspaceInviteEntity entity = new WorkspaceInviteEntity();
        entity.setId(invite.getId());
        entity.setWorkspaceId(invite.getWorkspaceId());
        entity.setEmail(invite.getEmail());
        entity.setRole(invite.getRole());
        entity.setTokenHash(invite.getTokenHash());
        entity.setInvitedBy(invite.getInvitedBy());
        entity.setCreatedAt(invite.getCreatedAt());
        entity.setExpiresAt(invite.getExpiresAt());
        entity.setAcceptedAt(invite.getAcceptedAt());
        entity.setAcceptedBy(invite.getAcceptedBy());
        entity.setRevokedAt(invite.getRevokedAt());
        return entity;
    }

    public static WorkspaceInvite toDomain(WorkspaceInviteEntity entity) {
        return WorkspaceInvite.restore(
                entity.getId(),
                entity.getWorkspaceId(),
                entity.getEmail(),
                entity.getRole(),
                entity.getTokenHash(),
                entity.getInvitedBy(),
                entity.getCreatedAt(),
                entity.getExpiresAt(),
                entity.getAcceptedAt(),
                entity.getAcceptedBy(),
                entity.getRevokedAt()
        );
    }
}
