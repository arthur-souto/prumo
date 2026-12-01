package io.github.arthursouto.prumo.domain.model.workspace;

import java.time.Instant;
import java.util.UUID;

public record WorkspaceActivity(
        UUID id,
        UUID workspaceId,
        UUID actorId,
        UUID targetUserId,
        WorkspaceActivityType type,
        String fromValue,
        String toValue,
        Instant createdAt
) {

    public static WorkspaceActivity roleChanged(UUID workspaceId, UUID actorId, RoleChange change) {
        return new WorkspaceActivity(UUID.randomUUID(), workspaceId, actorId, change.userId(), WorkspaceActivityType.MEMBER_ROLE_CHANGED,
                change.from().name(), change.to().name(), Instant.now());
    }
}
