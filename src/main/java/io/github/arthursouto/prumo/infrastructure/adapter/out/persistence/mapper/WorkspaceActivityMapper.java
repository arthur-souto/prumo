package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.mapper;

import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceActivity;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity.WorkspaceActivityEntity;

public final class WorkspaceActivityMapper {

    private WorkspaceActivityMapper() {
    }

    public static WorkspaceActivityEntity toEntity(WorkspaceActivity activity) {
        WorkspaceActivityEntity entity = new WorkspaceActivityEntity();
        entity.setId(activity.id());
        entity.setWorkspaceId(activity.workspaceId());
        entity.setActorId(activity.actorId());
        entity.setTargetUserId(activity.targetUserId());
        entity.setType(activity.type());
        entity.setFromValue(activity.fromValue());
        entity.setToValue(activity.toValue());
        entity.setCreatedAt(activity.createdAt());
        return entity;
    }

    public static WorkspaceActivity toDomain(WorkspaceActivityEntity entity) {
        return new WorkspaceActivity(
                entity.getId(),
                entity.getWorkspaceId(),
                entity.getActorId(),
                entity.getTargetUserId(),
                entity.getType(),
                entity.getFromValue(),
                entity.getToValue(),
                entity.getCreatedAt()
        );
    }
}
