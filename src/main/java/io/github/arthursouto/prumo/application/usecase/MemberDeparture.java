package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.out.RealtimePublisherPort;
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
 * Once that is saved, the person's real-time streams in the workspace are closed: they stop receiving its messages
 * right away, not when their token expires.
 */
final class MemberDeparture {

    private MemberDeparture() {
    }

    static List<UUID> record(WorkspaceRepositoryPort workspaceRepository, RealtimePublisherPort publisher,
                             UUID workspaceId, UUID memberId, UUID actorId) {
        List<UUID> unassigned = workspaceRepository.removeMember(workspaceId, memberId, storyId -> Activity.of(workspaceId, storyId,
                null, actorId, ChangeSource.USER, ActivityType.STORY_ASSIGNED, memberId.toString(), null));
        publisher.close(workspaceId, memberId);
        return unassigned;
    }
}
