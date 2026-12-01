package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.result.CommentView;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.SubtaskRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceEventPort;
import io.github.arthursouto.prumo.application.port.out.realtime.BoardPayloads;
import io.github.arthursouto.prumo.application.port.out.realtime.EventActor;
import io.github.arthursouto.prumo.application.port.out.realtime.LatePayload;
import io.github.arthursouto.prumo.application.port.out.realtime.WorkspaceEvent;
import io.github.arthursouto.prumo.domain.model.comment.Comment;
import io.github.arthursouto.prumo.domain.model.story.Subtask;
import io.github.arthursouto.prumo.domain.model.story.SubtaskProgress;
import io.github.arthursouto.prumo.domain.model.story.UserStory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Tells the live board what a use case changed. A use case collects its changes in a {@link Batch} and publishes it as
 * its last statement, once every write succeeded: nothing is published on a path that throws, and the services are
 * not transactional, so publishing earlier could announce a change that is then not saved.
 *
 * <p>Every use case that writes through {@code StoryRepositoryPort}, {@code SubtaskRepositoryPort} or
 * {@code CommentRepositoryPort} publishes here (a guard test keeps it so). Payloads are built when the batch is
 * published, so the subtask progress and the keys they carry are the ones after every write.</p>
 *
 * <p>A batch touching more than {@link #BULK_LIMIT} stories becomes a single {@code board.changed}: one operation
 * never produces more than {@code BULK_LIMIT} card events, and the clients reload the board once instead.</p>
 */
public class WorkspaceEvents {

    /** Past this many stories, a batch is sent as one {@code board.changed} instead of one event per change. */
    public static final int BULK_LIMIT = 20;

    private final WorkspaceEventPort port;
    private final StoryRepositoryPort storyRepository;
    private final SubtaskRepositoryPort subtaskRepository;

    public WorkspaceEvents(WorkspaceEventPort port, StoryRepositoryPort storyRepository, SubtaskRepositoryPort subtaskRepository) {
        this.port = port;
        this.storyRepository = storyRepository;
        this.subtaskRepository = subtaskRepository;
    }

    public Batch batch(UUID workspaceId, Actor actor) {
        return new Batch(workspaceId, actor);
    }

    /** The changes of one operation, in the order they happened. Not thread-safe: one per use case call. */
    public final class Batch {

        private final UUID workspaceId;
        private final EventActor actor;
        private final List<Pending> pending = new ArrayList<>();
        private final Map<UUID, String> keys = new HashMap<>();
        private final Map<UUID, Long> versions = new HashMap<>();
        private String boardReason;

        private Batch(UUID workspaceId, Actor actor) {
            this.workspaceId = workspaceId;
            this.actor = new EventActor(actor.userId(), actor.source());
        }

        public Batch storyCreated(UserStory story) {
            keys.put(story.getId(), story.getKey());
            versions.put(story.getId(), story.getVersion());
            return add(new Pending(BoardPayloads.STORY_CREATED, story.getId(), null, new LinkedHashSet<>()));
        }

        /** Nothing is published when {@code changed} is empty. Changes to the same story in a batch are merged. */
        public Batch storyUpdated(UserStory story, List<String> changed) {
            keys.put(story.getId(), story.getKey());
            versions.put(story.getId(), story.getVersion());
            return storyUpdated(story.getId(), changed);
        }

        /** For a story the caller only has the id of; it is skipped if it no longer exists when the batch is published. */
        public Batch storyUpdated(UUID storyId, List<String> changed) {
            if (changed.isEmpty()) {
                return this;
            }

            for (Pending existing : pending) {
                if (existing.type().equals(BoardPayloads.STORY_UPDATED) && existing.storyId().equals(storyId)) {
                    existing.changed().addAll(changed);
                    return this;
                }
            }

            return add(new Pending(BoardPayloads.STORY_UPDATED, storyId, null, new LinkedHashSet<>(changed)));
        }

        /**
         * The story is already saved in its new place; {@code afterStoryId} is the story right above it there, as the
         * move found it. The event carries the story above it <em>when it gets its version</em>, read from the column
         * under the workspace's sequencer: two moves into the same column that were saved in one order and published
         * in the other still tell the clients the order the database has. {@code afterStoryId} is what is sent when
         * that cannot be read (the story is no longer in the column, or the read fails).
         */
        public Batch storyMoved(UserStory story, UUID fromColumnId, UUID afterStoryId) {
            keys.put(story.getId(), story.getKey());
            return add(new Pending(BoardPayloads.STORY_MOVED, story.getId(), new BoardPayloads.StoryMoved(story.getId(),
                    story.getKey(), fromColumnId, story.getColumnId(), afterStoryId, story.getColumnSource(), story.getVersion()), null));
        }

        public Batch storyDeleted(UserStory story) {
            return add(new Pending(BoardPayloads.STORY_DELETED, story.getId(),
                    new BoardPayloads.StoryDeleted(story.getId(), story.getKey()), null));
        }

        public Batch subtaskCreated(Subtask subtask) {
            return add(new Pending(BoardPayloads.SUBTASK_CREATED, subtask.getStoryId(), subtask, new LinkedHashSet<>()));
        }

        public Batch subtaskUpdated(Subtask subtask, List<String> changed) {
            if (changed.isEmpty()) {
                return this;
            }
            return add(new Pending(BoardPayloads.SUBTASK_UPDATED, subtask.getStoryId(), subtask, new LinkedHashSet<>(changed)));
        }

        public Batch subtaskDeleted(Subtask subtask) {
            return add(new Pending(BoardPayloads.SUBTASK_DELETED, subtask.getStoryId(), subtask, new LinkedHashSet<>()));
        }

        public Batch commentCreated(CommentView comment) {
            return add(new Pending(BoardPayloads.COMMENT_CREATED, comment.comment().getStoryId(), comment, null));
        }

        public Batch commentUpdated(CommentView comment) {
            return add(new Pending(BoardPayloads.COMMENT_UPDATED, comment.comment().getStoryId(), comment, null));
        }

        public Batch commentDeleted(Comment comment) {
            return add(new Pending(BoardPayloads.COMMENT_DELETED, comment.getStoryId(), comment, null));
        }

        /** Something only a reload shows (columns, settings, a sprint): the whole batch becomes one {@code board.changed}. */
        public Batch boardChanged(String reason) {
            if (boardReason == null) {
                boardReason = reason;
            }
            return this;
        }

        /** Sends the batch: nothing when it is empty, one {@code board.changed} when it is too wide. */
        public void publish() {
            if (boardReason == null && pending.isEmpty()) {
                return;
            }

            Set<UUID> stories = new LinkedHashSet<>();
            pending.forEach(change -> stories.add(change.storyId()));

            if (boardReason != null || stories.size() > BULK_LIMIT) {
                port.publish(workspaceId, List.of(new WorkspaceEvent(BoardPayloads.BOARD_CHANGED, actor,
                        new BoardPayloads.BoardChanged(boardReason == null ? BoardPayloads.BULK : boardReason))));
                return;
            }

            Map<UUID, SubtaskProgress> progress = progress();
            List<WorkspaceEvent> events = new ArrayList<>();

            for (Pending change : pending) {
                event(change, progress).ifPresent(events::add);
            }

            if (!events.isEmpty()) {
                port.publish(workspaceId, events);
            }
        }

        private Batch add(Pending change) {
            pending.add(change);
            return this;
        }

        private Map<UUID, SubtaskProgress> progress() {
            List<UUID> withSubtasks = pending.stream()
                    .filter(change -> change.type().startsWith("subtask."))
                    .map(Pending::storyId)
                    .distinct()
                    .toList();

            return withSubtasks.isEmpty() ? Map.of() : subtaskRepository.progressByStoryIds(withSubtasks);
        }

        private Optional<WorkspaceEvent> event(Pending change, Map<UUID, SubtaskProgress> progress) {
            return switch (change.type()) {
                case BoardPayloads.STORY_CREATED, BoardPayloads.STORY_UPDATED -> keyOf(change.storyId())
                        .map(key -> event(change.type(), new BoardPayloads.StoryChanged(change.storyId(), key,
                                List.copyOf(change.changed()), versions.get(change.storyId()))));
                case BoardPayloads.STORY_MOVED -> Optional.of(new WorkspaceEvent(change.type(), actor,
                        (LatePayload) () -> placedNow((BoardPayloads.StoryMoved) change.data())));
                case BoardPayloads.STORY_DELETED -> Optional.of(event(change.type(), change.data()));
                case BoardPayloads.SUBTASK_CREATED, BoardPayloads.SUBTASK_UPDATED, BoardPayloads.SUBTASK_DELETED -> {
                    Subtask subtask = (Subtask) change.data();
                    yield keyOf(change.storyId()).map(storyKey -> event(change.type(), new BoardPayloads.SubtaskChanged(
                            subtask.getId(), subtask.getKey(), subtask.getStoryId(), storyKey, List.copyOf(change.changed()),
                            BoardPayloads.Progress.of(progress.get(subtask.getStoryId())))));
                }
                case BoardPayloads.COMMENT_DELETED -> {
                    Comment comment = (Comment) change.data();
                    yield keyOf(change.storyId()).map(storyKey -> event(change.type(),
                            new BoardPayloads.CommentChanged(comment.getId(), storyKey, comment.getSubtaskKey(), null)));
                }
                default -> {
                    CommentView view = (CommentView) change.data();
                    Comment comment = view.comment();
                    yield keyOf(change.storyId()).map(storyKey -> new WorkspaceEvent(change.type(), actor,
                            new BoardPayloads.CommentChanged(comment.getId(), storyKey, comment.getSubtaskKey(), new BoardPayloads.CommentData(
                                    comment.getId(), comment.getAuthorId(), view.authorName(), view.authorAvatarUrl(),
                                    comment.getSubtaskKey(), comment.getBody(), comment.getCreatedAt(), comment.getEditedAt())),
                            new BoardPayloads.CommentChanged(comment.getId(), storyKey, comment.getSubtaskKey(), null)));
                }
            };
        }

        /** The move as the column is now: the story right above it, or the one the move found when it cannot be read. */
        private BoardPayloads.StoryMoved placedNow(BoardPayloads.StoryMoved moved) {
            try {
                List<UserStory> column = storyRepository.findAllByColumnId(moved.columnId());
                for (int index = 0; index < column.size(); index++) {
                    if (column.get(index).getId().equals(moved.storyId())) {
                        return new BoardPayloads.StoryMoved(moved.storyId(), moved.key(), moved.fromColumnId(), moved.columnId(),
                                index == 0 ? null : column.get(index - 1).getId(), moved.columnSource(), column.get(index).getVersion());
                    }
                }
            } catch (RuntimeException unreadable) {
                // the move's own answer stands
            }
            return moved;
        }

        private WorkspaceEvent event(String type, Object payload) {
            return new WorkspaceEvent(type, actor, payload);
        }

        /** The story's key, looked up once per batch; empty when the story is gone. */
        private Optional<String> keyOf(UUID storyId) {
            if (!keys.containsKey(storyId)) {
                Optional<UserStory> story = storyRepository.findById(storyId);
                keys.put(storyId, story.map(UserStory::getKey).orElse(null));
                versions.put(storyId, story.map(UserStory::getVersion).orElse(null));
            }
            return Optional.ofNullable(keys.get(storyId));
        }
    }

    /** A change waiting for the batch to be published; its payload is built then. */
    private record Pending(String type, UUID storyId, Object data, Set<String> changed) {
    }
}
