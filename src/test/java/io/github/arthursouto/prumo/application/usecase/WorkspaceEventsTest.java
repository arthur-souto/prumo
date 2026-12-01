package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.SubtaskRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.realtime.BoardPayloads;
import io.github.arthursouto.prumo.application.port.out.realtime.EventActor;
import io.github.arthursouto.prumo.application.port.out.realtime.WorkspaceEvent;
import io.github.arthursouto.prumo.domain.model.board.Board;
import io.github.arthursouto.prumo.domain.model.board.ColumnKind;
import io.github.arthursouto.prumo.domain.model.story.ChangeSource;
import io.github.arthursouto.prumo.domain.model.story.Subtask;
import io.github.arthursouto.prumo.domain.model.story.SubtaskProgress;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkspaceEventsTest {

    @Mock
    private StoryRepositoryPort storyRepository;

    @Mock
    private SubtaskRepositoryPort subtaskRepository;

    private final TestEvents published = new TestEvents();
    private final UUID userId = UUID.randomUUID();
    private WorkspaceEvents events;
    private Workspace workspace;
    private Board board;

    @BeforeEach
    void setUp() {
        events = published.using(storyRepository, subtaskRepository);
        workspace = BoardFixtures.workspaceWith(userId);
        board = BoardFixtures.boardFor(workspace);
    }

    private UserStory story(int number) {
        return BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), number, "M");
    }

    @Test
    void aMoveCarriesTheStoryAboveItWhenTheEventGetsItsVersionNotWhenTheMoveWasMade() {
        UserStory above = story(1);
        UserStory moved = story(2);
        UserStory below = story(3);
        UUID foundAfter = UUID.randomUUID();
        // the move found `foundAfter` above, but by the time the event is built the column holds `above` there
        when(storyRepository.findAllByColumnId(moved.getColumnId())).thenReturn(List.of(above, moved, below));

        events.batch(workspace.getId(), Actor.user(userId)).storyMoved(moved, UUID.randomUUID(), foundAfter).publish();

        BoardPayloads.StoryMoved payload = (BoardPayloads.StoryMoved) published.all().getFirst().payload();
        assertThat(payload.afterStoryId()).isEqualTo(above.getId());
        assertThat(payload.storyId()).isEqualTo(moved.getId());
    }

    @Test
    void aMoveAtTheTopOfTheColumnHasNoStoryAbove() {
        UserStory moved = story(1);
        when(storyRepository.findAllByColumnId(moved.getColumnId())).thenReturn(List.of(moved, story(2)));

        events.batch(workspace.getId(), Actor.user(userId)).storyMoved(moved, UUID.randomUUID(), UUID.randomUUID()).publish();

        assertThat(((BoardPayloads.StoryMoved) published.all().getFirst().payload()).afterStoryId()).isNull();
    }

    @Test
    void aMoveKeepsWhatItFoundWhenTheColumnCannotBeReadOrNoLongerHasTheStory() {
        UserStory moved = story(1);
        UUID foundAfter = UUID.randomUUID();
        when(storyRepository.findAllByColumnId(moved.getColumnId())).thenReturn(List.of(story(2))).thenThrow(new IllegalStateException("db down"));

        events.batch(workspace.getId(), Actor.user(userId)).storyMoved(moved, UUID.randomUUID(), foundAfter).publish();
        events.batch(workspace.getId(), Actor.user(userId)).storyMoved(moved, UUID.randomUUID(), foundAfter).publish();

        assertThat(published.all()).extracting(event -> ((BoardPayloads.StoryMoved) event.payload()).afterStoryId())
                .containsExactly(foundAfter, foundAfter);
    }

    @Test
    void anEmptyBatchPublishesNothing() {
        events.batch(workspace.getId(), Actor.user(userId)).storyUpdated(story(1), List.of()).publish();

        assertThat(published.batches).isEmpty();
    }

    @Test
    void updatesOfTheSameStoryAreMergedAndTheBatchIsPublishedAtOnce() {
        UserStory story = story(1);
        UserStory deleted = story(2);
        EventActor github = new EventActor(null, ChangeSource.GITHUB);

        events.batch(workspace.getId(), Actor.GITHUB)
                .storyUpdated(story, List.of("pullRequests"))
                .storyDeleted(deleted)
                .storyUpdated(story, List.of("pullRequests", "title"))
                .publish();

        assertThat(published.batches).hasSize(1);
        assertThat(published.all()).containsExactly(
                new WorkspaceEvent(BoardPayloads.STORY_UPDATED, github,
                        new BoardPayloads.StoryChanged(story.getId(), "PRU-1", List.of("pullRequests", "title"))),
                new WorkspaceEvent(BoardPayloads.STORY_DELETED, github, new BoardPayloads.StoryDeleted(deleted.getId(), "PRU-2")));
    }

    @Test
    void moreThanTheBulkLimitOfStoriesBecomesOneBoardReload() {
        WorkspaceEvents.Batch atLimit = events.batch(workspace.getId(), Actor.user(userId));
        WorkspaceEvents.Batch pastLimit = events.batch(workspace.getId(), Actor.user(userId));
        for (int number = 1; number <= WorkspaceEvents.BULK_LIMIT; number++) {
            atLimit.storyUpdated(story(number), List.of("sprint"));
            pastLimit.storyUpdated(story(number), List.of("sprint"));
        }
        pastLimit.storyUpdated(story(99), List.of("sprint"));

        atLimit.publish();
        pastLimit.publish();

        assertThat(published.batches.get(0)).hasSize(WorkspaceEvents.BULK_LIMIT);
        assertThat(published.batches.get(1)).containsExactly(new WorkspaceEvent(BoardPayloads.BOARD_CHANGED,
                new EventActor(userId, ChangeSource.USER), new BoardPayloads.BoardChanged(BoardPayloads.BULK)));
    }

    @Test
    void aBoardWideChangeReplacesTheCardEventsOfItsBatch() {
        events.batch(workspace.getId(), Actor.user(userId))
                .storyUpdated(story(1), List.of("sprint"))
                .boardChanged(BoardPayloads.SPRINT)
                .publish();

        assertThat(published.all()).extracting(WorkspaceEvent::type).containsExactly(BoardPayloads.BOARD_CHANGED);
        assertThat(published.all().get(0).payload()).isEqualTo(new BoardPayloads.BoardChanged(BoardPayloads.SPRINT));
    }

    @Test
    void subtaskEventsCarryTheStoryKeyAndTheProgressAfterTheBatchFromOneQuery() {
        UserStory story = story(1);
        Subtask first = Subtask.create(story.getId(), workspace.getId(), 2, "PRU-2", "A", null, 0);
        Subtask second = Subtask.create(story.getId(), workspace.getId(), 3, "PRU-3", "B", null, 1);
        when(storyRepository.findById(story.getId())).thenReturn(Optional.of(story));
        when(subtaskRepository.progressByStoryIds(List.of(story.getId()))).thenReturn(Map.of(story.getId(), new SubtaskProgress(2, 1)));

        events.batch(workspace.getId(), Actor.user(userId)).subtaskCreated(first).subtaskDeleted(second).publish();

        assertThat(published.all()).extracting(WorkspaceEvent::payload).containsExactly(
                new BoardPayloads.SubtaskChanged(first.getId(), "PRU-2", story.getId(), "PRU-1", List.of(), new BoardPayloads.Progress(2, 1)),
                new BoardPayloads.SubtaskChanged(second.getId(), "PRU-3", story.getId(), "PRU-1", List.of(), new BoardPayloads.Progress(2, 1)));
        verify(storyRepository).findById(story.getId());
    }

    @Test
    void aChangeToAStoryThatNoLongerExistsIsSkipped() {
        UUID gone = UUID.randomUUID();
        when(storyRepository.findById(gone)).thenReturn(Optional.empty());

        events.batch(workspace.getId(), Actor.user(userId)).storyUpdated(gone, List.of("assignee")).publish();

        assertThat(published.batches).isEmpty();
        verify(subtaskRepository, never()).progressByStoryIds(any());
    }
}
