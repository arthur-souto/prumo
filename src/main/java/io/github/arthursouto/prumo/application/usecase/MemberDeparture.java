package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.model.activity.Activity;
import io.github.arthursouto.prumo.domain.model.activity.ActivityType;
import io.github.arthursouto.prumo.domain.model.story.ChangeSource;

import java.util.List;
import java.util.UUID;

/**
 * What removing and leaving share once the workspace has accepted the departure: the membership goes away and the
 * person's stories are unassigned in the same transaction, each with a {@code STORY_ASSIGNED} entry by the person who
 * acted (the admin who removed, or the member who left), so the story history explains why the assignee disappeared.
 */
final class MemberDeparture {

    private MemberDeparture() {
    }

    static List<UUID> record(WorkspaceRepositoryPort workspaceRepository, UUID workspaceId, UUID memberId, UUID actorId) {
        return workspaceRepository.removeMember(workspaceId, memberId, storyId -> Activity.of(workspaceId, storyId, null, actorId,
                ChangeSource.USER, ActivityType.STORY_ASSIGNED, memberId.toString(), null));
    }
}
