package io.github.arthursouto.prumo.application.exceptions;

import io.github.arthursouto.prumo.domain.model.story.UserStory;

import java.util.List;

/**
 * An edit was sent from a version of the story that is no longer the current one, and it could not be applied without
 * overwriting someone else's change (HTTP 409, code {@code STORY_VERSION_CONFLICT}). Nothing was written.
 *
 * <p>It carries what the client needs to resolve it: the story as it is now, and the fields that really conflict
 * (empty when the edit did not say which version of each field it started from, so nothing could be merged).</p>
 */
public class StoryVersionConflictException extends RuntimeException {

    public static final String CODE = "STORY_VERSION_CONFLICT";

    private final transient UserStory current;
    private final transient List<FieldConflict> conflicts;

    public StoryVersionConflictException(UserStory current, List<FieldConflict> conflicts) {
        super("The story was changed by someone else");
        this.current = current;
        this.conflicts = List.copyOf(conflicts);
    }

    /** The story as it is now. */
    public UserStory getCurrent() {
        return current;
    }

    public List<FieldConflict> getConflicts() {
        return conflicts;
    }

    /**
     * One editable field that both the editor and someone else changed.
     *
     * @param field   the field name: title, description, priority, points, labels or criteria
     * @param base    the value the editor started from
     * @param current the value now stored (the colleague's)
     * @param mine    the value the editor sent
     */
    public record FieldConflict(String field, Object base, Object current, Object mine) {
    }
}
