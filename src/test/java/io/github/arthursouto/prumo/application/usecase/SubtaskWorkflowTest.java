package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.out.ActivityRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.SubtaskRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.StoryChangedException;
import io.github.arthursouto.prumo.domain.model.board.Board;
import io.github.arthursouto.prumo.domain.model.board.ColumnKind;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SubtaskWorkflowTest {

    @Mock
    private StoryRepositoryPort storyRepository;

    @Mock
    private ActivityRepositoryPort activityRepository;

    private final TestEvents published = new TestEvents();
    private SubtaskWorkflow workflow;
    private Workspace workspace;
    private Board board;
    private UserStory story;

    @BeforeEach
    void setUp() {
        workflow = new SubtaskWorkflow(mock(SubtaskRepositoryPort.class), storyRepository, new ActivityLog(activityRepository));
        workspace = BoardFixtures.workspaceWith(UUID.randomUUID());
        board = BoardFixtures.boardFor(workspace);
        story = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 1, "a").withVersion(1L);
    }

    private WorkspaceEvents.Batch batch() {
        return published.using(storyRepository, mock(SubtaskRepositoryPort.class)).batch(workspace.getId(), Actor.GITHUB);
    }

    @Test
    void anAutomaticMoveThatLosesARaceReadsTheStoryAgainAndMovesIt() {
        UserStory fresh = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 1, "a").withVersion(2L);
        when(storyRepository.findAllByColumnId(any())).thenReturn(List.of());
        when(storyRepository.save(story)).thenThrow(new StoryChangedException());
        when(storyRepository.save(fresh)).thenReturn(fresh);
        when(storyRepository.findById(story.getId())).thenReturn(Optional.of(fresh));

        WorkspaceEvents.Batch batch = batch();
        workflow.moveStory(board, story, ColumnKind.DONE, Actor.GITHUB, batch);
        batch.publish();

        assertThat(fresh.getColumnId()).isEqualTo(BoardFixtures.column(board, ColumnKind.DONE).getId());
        assertThat(published.types()).containsExactly("story.moved");
    }

    @Test
    void itGivesUpAfterThreeAttemptsAndDoesNotAnnounceAMoveThatWasNotSaved() {
        when(storyRepository.findAllByColumnId(any())).thenReturn(List.of());
        when(storyRepository.save(any(UserStory.class))).thenThrow(new StoryChangedException());
        // every read gives the story as stored (still in To Do), not the copy the failed attempt moved
        when(storyRepository.findById(story.getId())).thenAnswer(call ->
                Optional.of(BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 1, "a").withVersion(2L)));

        WorkspaceEvents.Batch batch = batch();

        assertThatThrownBy(() -> workflow.moveStory(board, story, ColumnKind.DONE, Actor.GITHUB, batch)).isInstanceOf(StoryChangedException.class);
        verify(storyRepository, times(3)).save(any(UserStory.class));
        batch.publish();
        assertThat(published.types()).isEmpty();
    }

    @Test
    void aStoryDeletedMeanwhileEndsTheMoveQuietly() {
        when(storyRepository.findAllByColumnId(any())).thenReturn(List.of());
        when(storyRepository.save(story)).thenThrow(new StoryChangedException());
        when(storyRepository.findById(story.getId())).thenReturn(Optional.empty());

        workflow.moveStory(board, story, ColumnKind.DONE, Actor.GITHUB, batch());

        verify(storyRepository, times(1)).save(any(UserStory.class));
    }
}
