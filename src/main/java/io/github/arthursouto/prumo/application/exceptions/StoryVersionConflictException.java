package io.github.arthursouto.prumo.application.exceptions;

import io.github.arthursouto.prumo.domain.model.story.StoryMerge;
import io.github.arthursouto.prumo.domain.model.story.UserStory;

import java.util.List;

/**
 * An edit was sent from a version of the story that is no longer the current one, and it could not be applied without
 * overwriting someone else's change (HTTP 409, code {@code STORY_VERSION_CONFLICT}). Nothing was written.
 *
 * <p>It carries what the client needs to resolve it: the story as it is now, and the fields that really conflict.
 * {@code conflicts} is empty when the edit did not say which values it started from (so nothing could be merged), or
 * when the story kept changing while the merge was being saved: the client then reads the story again.</p>
 */
public class StoryVersionConflictException extends RuntimeException {

    public static final String CODE = "STORY_VERSION_CONFLICT";

    private final transient UserStory current;
    private final transient List<StoryMerge.Conflict> conflicts;

    public StoryVersionConflictException(UserStory current, List<StoryMerge.Conflict> conflicts) {
        super("The story was changed by someone else");
        this.current = current;
        this.conflicts = List.copyOf(conflicts);
    }

    /** The story as it is now. */
    public UserStory getCurrent() {
        return current;
    }

    public List<StoryMerge.Conflict> getConflicts() {
        return conflicts;
    }
}
