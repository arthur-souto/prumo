package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.github.arthursouto.prumo.application.port.in.result.WorkspaceActivityView;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceActivity;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceActivityType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "One entry of the administrative history of a workspace")
public record WorkspaceActivityResponse(
        UUID id,
        WorkspaceActivityType type,
        @Schema(description = "Who made the change; null when the user no longer exists") UUID actorId,
        @Schema(description = "Null when the user no longer exists") String actorName,
        @Schema(description = "The actor's picture; null when they have none") String actorAvatarUrl,
        @Schema(description = "Whose role changed; null when the user no longer exists") UUID targetUserId,
        @Schema(description = "Null when the user no longer exists") String targetName,
        @Schema(description = "Previous value: for MEMBER_ROLE_CHANGED, the previous role") String from,
        @Schema(description = "New value: for MEMBER_ROLE_CHANGED, the new role") String to,
        Instant createdAt
) {

    public static WorkspaceActivityResponse from(WorkspaceActivityView view) {
        WorkspaceActivity activity = view.activity();

        return new WorkspaceActivityResponse(
                activity.id(),
                activity.type(),
                activity.actorId(),
                view.actorName(),
                view.actorAvatarUrl(),
                activity.targetUserId(),
                view.targetName(),
                activity.fromValue(),
                activity.toValue(),
                activity.createdAt()
        );
    }
}
