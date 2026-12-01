package io.github.arthursouto.prumo.application.port.out.realtime;

import io.github.arthursouto.prumo.domain.model.story.ChangeSource;
import io.github.arthursouto.prumo.domain.model.story.SubtaskProgress;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The live board's event types and their payloads. Each event also carries the common header (epoch, version, at,
 * origin, actor), added when it is published. Payloads hold ids and what any member of the workspace can already read:
 * never an e-mail, a role or a token. See docs/cowork.md for the table.
 */
public final class BoardPayloads {

    public static final String STORY_CREATED = "story.created";
    public static final String STORY_UPDATED = "story.updated";
    public static final String STORY_MOVED = "story.moved";
    public static final String STORY_DELETED = "story.deleted";
    public static final String SUBTASK_CREATED = "subtask.created";
    public static final String SUBTASK_UPDATED = "subtask.updated";
    public static final String SUBTASK_DELETED = "subtask.deleted";
    public static final String COMMENT_CREATED = "comment.created";
    public static final String COMMENT_UPDATED = "comment.updated";
    public static final String COMMENT_DELETED = "comment.deleted";
    public static final String BOARD_CHANGED = "board.changed";
    /** Sent on every connection, right after the presence snapshot; not an event itself (no version of its own). */
    public static final String WORKSPACE_SYNC = "workspace.sync";

    /** Reasons of {@code board.changed}. */
    public static final String COLUMNS = "columns";
    public static final String SETTINGS = "settings";
    public static final String SPRINT = "sprint";
    public static final String BULK = "bulk";
    public static final String TOO_LARGE = "too-large";

    private BoardPayloads() {
    }

    /**
     * A story was created or changed: the client fetches it. {@code changed} names the fields, empty on creation.
     * {@code version} is the story's version after the change (see {@code UserStory.getVersion}), null when unknown.
     */
    public record StoryChanged(UUID storyId, String key, List<String> changed, Long version) {

        public StoryChanged(UUID storyId, String key, List<String> changed) {
            this(storyId, key, changed, null);
        }
    }

    /**
     * A story moved; {@code afterStoryId} is the story right above it in its column after the move, null at the top.
     * {@code version} is the story's version after the move, null when unknown.
     */
    public record StoryMoved(UUID storyId, String key, UUID fromColumnId, UUID columnId, UUID afterStoryId,
                             ChangeSource columnSource, Long version) {

        public StoryMoved(UUID storyId, String key, UUID fromColumnId, UUID columnId, UUID afterStoryId, ChangeSource columnSource) {
            this(storyId, key, fromColumnId, columnId, afterStoryId, columnSource, null);
        }
    }

    public record StoryDeleted(UUID storyId, String key) {
    }

    /** A subtask changed; {@code progress} is its story's subtask progress after the change. */
    public record SubtaskChanged(UUID subtaskId, String key, UUID storyId, String storyKey, List<String> changed,
                                 Progress progress) {
    }

    public record Progress(int total, int done) {

        public static Progress of(SubtaskProgress progress) {
            return progress == null ? new Progress(0, 0) : new Progress(progress.total(), progress.done());
        }
    }

    /** A comment changed; {@code comment} is set for created and updated, and left out when it is too large to send. */
    public record CommentChanged(UUID commentId, String storyKey, String subtaskKey, CommentData comment) {
    }

    /** A comment as the comments endpoint shows it, without {@code mine}, which each client works out for itself. */
    public record CommentData(UUID id, UUID authorId, String authorName, String authorAvatarUrl, String subtaskKey,
                              String body, Instant createdAt, Instant editedAt) {
    }

    /**
     * Where the log stands when a stream opens. {@code resync} tells the client its board cannot be caught up (another
     * epoch, too much missed) and must be reloaded; otherwise {@code replayed} events follow, right after this.
     */
    public record Sync(String epoch, long version, boolean resync, int replayed) {
    }

    /** Something too wide to describe card by card changed: the client reloads the board. */
    public record BoardChanged(String reason) {
    }
}
