package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.UpdateStoryUseCase;
import io.github.arthursouto.prumo.application.port.in.command.RenameStoryCommand;
import io.github.arthursouto.prumo.application.port.in.command.UpdateStoryCommand;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.PermissionDeniedException;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.board.Board;
import io.github.arthursouto.prumo.domain.model.board.ColumnKind;
import io.github.arthursouto.prumo.domain.model.story.ChangeSource;
import io.github.arthursouto.prumo.domain.model.story.ChecklistItem;
import io.github.arthursouto.prumo.domain.model.story.StoryPriority;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RenameStoryServiceTest {

    @Mock
    private WorkspaceRepositoryPort workspaceRepository;

    @Mock
    private StoryRepositoryPort storyRepository;

    @Mock
    private UpdateStoryUseCase updateStory;

    private final UUID userId = UUID.randomUUID();
    private Workspace workspace;
    private UserStory story;
    private RenameStoryService service;

    @BeforeEach
    void setUp() {
        workspace = BoardFixtures.workspaceWith(userId);
        Board board = BoardFixtures.boardFor(workspace);
        story = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 1, "a").withVersion(7L);
        story.update("Old title", "The description", StoryPriority.HIGH, 5, List.of("api"),
                List.of(new ChecklistItem(UUID.randomUUID(), "First", true), new ChecklistItem(UUID.randomUUID(), "Second", false)));
        service = new RenameStoryService(new StoryLookup(new WorkspaceAccess(workspaceRepository), storyRepository), updateStory);
    }

    private void asMember() {
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));
        when(storyRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-1")).thenReturn(Optional.of(story));
    }

    @Test
    void sendsTheNewTitleAndEveryOtherFieldAsItIsWithTheVersionItRead() {
        asMember();
        UserStory renamed = mock(UserStory.class);
        when(updateStory.execute(org.mockito.ArgumentMatchers.any())).thenReturn(renamed);

        UserStory result = service.execute(new RenameStoryCommand(userId, workspace.getId(), "PRU-1", "New title", ChangeSource.AGENT));

        assertThat(result).isSameAs(renamed);
        ArgumentCaptor<UpdateStoryCommand> sent = ArgumentCaptor.forClass(UpdateStoryCommand.class);
        verify(updateStory).execute(sent.capture());
        UpdateStoryCommand command = sent.getValue();
        assertThat(command.title()).isEqualTo("New title");
        assertThat(command.description()).isEqualTo("The description");
        assertThat(command.priority()).isEqualTo(StoryPriority.HIGH);
        assertThat(command.storyPoints()).isEqualTo(5);
        assertThat(command.labels()).containsExactly("api");
        assertThat(command.version()).isEqualTo(7L);
        assertThat(command.source()).isEqualTo(ChangeSource.AGENT);
        assertThat(command.userId()).isEqualTo(userId);
    }

    @Test
    void keepsTheIdAndTheStateOfEveryCriterionSoItsEvidenceStaysLinked() {
        asMember();
        when(updateStory.execute(org.mockito.ArgumentMatchers.any())).thenReturn(story);

        service.execute(new RenameStoryCommand(userId, workspace.getId(), "PRU-1", "New title", null));

        ArgumentCaptor<UpdateStoryCommand> sent = ArgumentCaptor.forClass(UpdateStoryCommand.class);
        verify(updateStory).execute(sent.capture());
        List<ChecklistItem> stored = story.getAcceptanceCriteria();
        assertThat(sent.getValue().acceptanceCriteria()).extracting("id", "text", "done")
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(stored.get(0).id(), "First", true),
                        org.assertj.core.groups.Tuple.tuple(stored.get(1).id(), "Second", false));
        assertThat(sent.getValue().source()).isEqualTo(ChangeSource.USER);
    }

    @Test
    void theValuesItReadGoAsTheBaseSoAnotherFieldChangedMeanwhileIsMergedAndNotLost() {
        asMember();
        when(updateStory.execute(org.mockito.ArgumentMatchers.any())).thenReturn(story);

        service.execute(new RenameStoryCommand(userId, workspace.getId(), "PRU-1", "New title", ChangeSource.AGENT));

        ArgumentCaptor<UpdateStoryCommand> sent = ArgumentCaptor.forClass(UpdateStoryCommand.class);
        verify(updateStory).execute(sent.capture());
        UpdateStoryCommand.Base base = sent.getValue().base();
        assertThat(base.title()).isEqualTo("Old title");
        assertThat(base.description()).isEqualTo("The description");
        assertThat(base.priority()).isEqualTo(StoryPriority.HIGH);
        assertThat(base.acceptanceCriteria()).hasSize(2);
    }

    @Test
    void aViewerCannotRenameAndNothingIsSent() {
        UUID viewer = UUID.randomUUID();
        workspace.addMember(viewer, WorkspaceRole.VIEWER, Instant.now());
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));

        assertThatThrownBy(() -> service.execute(new RenameStoryCommand(viewer, workspace.getId(), "PRU-1", "New", ChangeSource.AGENT)))
                .isInstanceOf(PermissionDeniedException.class);
        verifyNoInteractions(updateStory);
    }

    @Test
    void aStrangerDoesNotEvenLearnTheWorkspaceExists() {
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));

        assertThatThrownBy(() -> service.execute(new RenameStoryCommand(UUID.randomUUID(), workspace.getId(), "PRU-1", "New", null)))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(updateStory);
    }
}
