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
 * Once that is saved, the person goes offline in the workspace (the others are told) and their real-time streams in it
 * are closed: they stop receiving its messages right away, not when their token expires. Then the live board is told
 * about the unassigned stories (one {@code board.changed} when there are many).
 */
final class MemberDeparture {

    private MemberDeparture() {
    }

    static List<UUID> record(WorkspaceRepositoryPort workspaceRepository, Presences presences, WorkspaceEvents events,
                             UUID workspaceId, UUID memberId, UUID actorId) {
        List<UUID> unassigned = workspaceRepository.removeMember(workspaceId, memberId, storyId -> Activity.of(workspaceId, storyId,
                null, actorId, ChangeSource.USER, ActivityType.STORY_ASSIGNED, memberId.toString(), null));
        presences.evict(workspaceId, memberId);

        // after the eviction, so the person who left does not get these
        WorkspaceEvents.Batch batch = events.batch(workspaceId, Actor.user(actorId));
        unassigned.forEach(storyId -> batch.storyUpdated(storyId, List.of("assignee")));
        batch.publish();

        return unassigned;
    }
}
