package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.exceptions.StoryVersionConflictException;
import io.github.arthursouto.prumo.application.port.out.SubtaskRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.realtime.BoardPayloads;
import io.github.arthursouto.prumo.domain.exceptions.StoryChangedException;
import io.github.arthursouto.prumo.domain.model.story.StoryMerge;
import io.github.arthursouto.prumo.domain.model.activity.ActivityType;
import io.github.arthursouto.prumo.domain.model.activity.Activity;
import io.github.arthursouto.prumo.application.port.in.command.ChecklistInput;
import io.github.arthursouto.prumo.application.port.in.command.CreateStoryCommand;
import io.github.arthursouto.prumo.application.port.in.command.DeleteStoryCommand;
import io.github.arthursouto.prumo.application.port.in.command.GetStoryQuery;
import io.github.arthursouto.prumo.application.port.in.command.ListStoriesQuery;
import io.github.arthursouto.prumo.application.port.in.command.SetChecklistItemDoneCommand;
import io.github.arthursouto.prumo.application.port.in.command.UpdateStoryCommand;
import io.github.arthursouto.prumo.application.port.out.ActivityRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.BoardRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.query.SortDirection;
import io.github.arthursouto.prumo.application.port.out.query.StorySearchCriteria;
import io.github.arthursouto.prumo.application.port.out.query.StorySort;
import io.github.arthursouto.prumo.application.port.out.result.PageResult;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.board.Board;
import io.github.arthursouto.prumo.domain.model.board.ColumnKind;
import io.github.arthursouto.prumo.domain.model.story.ChecklistItem;
import io.github.arthursouto.prumo.domain.model.story.StoryPriority;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StoryServicesTest {

    @Mock
    private ActivityRepositoryPort activityRepository;

    @Mock
    private WorkspaceRepositoryPort workspaceRepository;

    @Mock
    private BoardRepositoryPort boardRepository;

    @Mock
    private StoryRepositoryPort storyRepository;

    private final UUID userId = UUID.randomUUID();
    private Workspace workspace;
    private Board board;
    private WorkspaceAccess access;
    private BoardProvisioner provisioner;
    private StoryLookup lookup;

    @BeforeEach
    void setUp() {
        workspace = BoardFixtures.workspaceWith(userId);
        board = BoardFixtures.boardFor(workspace);
        access = new WorkspaceAccess(workspaceRepository);
        provisioner = new BoardProvisioner(boardRepository);
        lookup = new StoryLookup(access, storyRepository);
    }

    private CreateStoryCommand create(String title, UUID columnId) {
        return new CreateStoryCommand(
                userId,
                workspace.getId(),
                title,
                "  desc  ",
                null,
                3,
                List.of("api", "API", " ", "backend"),
                List.of(new ChecklistInput(null, "works", true), new ChecklistInput(null, "  ", false)),
                columnId
        );
    }

    private void asMember() {
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));
    }

    @Test
    void createsTheStoryInTheTodoColumnWithTheNextKeyAndTheLastRank() {
        asMember();
        UserStory existing = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 1, "V");
        when(boardRepository.findByWorkspaceId(workspace.getId())).thenReturn(Optional.of(board));
        when(boardRepository.allocateStoryNumber(workspace.getId())).thenReturn(2);
        when(storyRepository.findAllByColumnId(BoardFixtures.column(board, ColumnKind.TODO).getId()))
                .thenReturn(List.of(existing));
        when(storyRepository.save(any(UserStory.class))).thenAnswer(call -> call.getArgument(0));

        UserStory created = new CreateStoryService(access, provisioner, boardRepository, storyRepository, new ActivityLog(activityRepository), TestEvents.silent())
                .execute(create("  Reset  ", null));

        assertThat(created.getKey()).isEqualTo("PRU-2");
        assertThat(created.getNumber()).isEqualTo(2);
        assertThat(created.getTitle()).isEqualTo("Reset");
        assertThat(created.getDescription()).isEqualTo("desc");
        assertThat(created.getPriority()).isEqualTo(StoryPriority.MEDIUM);
        assertThat(created.getColumnId()).isEqualTo(BoardFixtures.column(board, ColumnKind.TODO).getId());
        assertThat(created.getRank()).isGreaterThan("V");
        assertThat(created.getLabels()).containsExactly("api", "backend");
        assertThat(created.getAcceptanceCriteria()).extracting(ChecklistItem::text).containsExactly("works");
        assertThat(created.getAcceptanceCriteria()).extracting(ChecklistItem::done).containsExactly(true);
    }

    @Test
    void aStoryCreatedByAnAgentIsRecordedAsTheAgentOfTheTokenOwner() {
        asMember();
        when(boardRepository.findByWorkspaceId(workspace.getId())).thenReturn(Optional.of(board));
        when(boardRepository.allocateStoryNumber(workspace.getId())).thenReturn(1);
        when(storyRepository.findAllByColumnId(BoardFixtures.column(board, ColumnKind.TODO).getId())).thenReturn(List.of());
        when(storyRepository.save(any(UserStory.class))).thenAnswer(call -> call.getArgument(0));

        new CreateStoryService(access, provisioner, boardRepository, storyRepository, new ActivityLog(activityRepository), TestEvents.silent())
                .execute(new CreateStoryCommand(userId, workspace.getId(), "Reset", null, null, null, List.of(), List.of(), null,
                        io.github.arthursouto.prumo.domain.model.story.ChangeSource.AGENT));

        ArgumentCaptor<Activity> recorded = ArgumentCaptor.forClass(Activity.class);
        verify(activityRepository).save(recorded.capture());
        assertThat(recorded.getValue().type()).isEqualTo(ActivityType.STORY_CREATED);
        assertThat(recorded.getValue().source()).isEqualTo(io.github.arthursouto.prumo.domain.model.story.ChangeSource.AGENT);
        assertThat(recorded.getValue().actorId()).isEqualTo(userId);
    }

    @Test
    void anEditByAnAgentIsRecordedAsTheAgentOfTheTokenOwner() {
        asMember();
        UserStory story = storedAt(4);
        when(storyRepository.save(story)).thenAnswer(call -> story.withVersion(5L));

        updateService(new TestEvents()).execute(new UpdateStoryCommand(userId, workspace.getId(), "PRU-1", "Renamed", null,
                StoryPriority.MEDIUM, null, List.of(), List.of(), 4L, null,
                io.github.arthursouto.prumo.domain.model.story.ChangeSource.AGENT));

        ArgumentCaptor<Activity> recorded = ArgumentCaptor.forClass(Activity.class);
        verify(activityRepository).save(recorded.capture());
        assertThat(recorded.getValue().source()).isEqualTo(io.github.arthursouto.prumo.domain.model.story.ChangeSource.AGENT);
        assertThat(recorded.getValue().actorId()).isEqualTo(userId);
    }

    @Test
    void createsInTheRequestedColumn() {
        asMember();
        UUID progress = BoardFixtures.column(board, ColumnKind.IN_PROGRESS).getId();
        when(boardRepository.findByWorkspaceId(workspace.getId())).thenReturn(Optional.of(board));
        when(boardRepository.allocateStoryNumber(workspace.getId())).thenReturn(1);
        when(storyRepository.findAllByColumnId(progress)).thenReturn(List.of());
        when(storyRepository.save(any(UserStory.class))).thenAnswer(call -> call.getArgument(0));

        UserStory created = new CreateStoryService(access, provisioner, boardRepository, storyRepository, new ActivityLog(activityRepository), TestEvents.silent())
                .execute(create("X", progress));

        assertThat(created.getColumnId()).isEqualTo(progress);
    }

    @Test
    void rejectsAColumnOfAnotherBoard() {
        asMember();
        when(boardRepository.findByWorkspaceId(workspace.getId())).thenReturn(Optional.of(board));

        assertThatThrownBy(() -> new CreateStoryService(access, provisioner, boardRepository, storyRepository, new ActivityLog(activityRepository), TestEvents.silent())
                .execute(create("X", UUID.randomUUID())))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(boardRepository, never()).allocateStoryNumber(any());
    }

    @Test
    void strangersCannotCreateAndConsumeNoNumber() {
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));
        CreateStoryCommand command = new CreateStoryCommand(
                UUID.randomUUID(), workspace.getId(), "X", null, null, null, null, null, null
        );

        assertThatThrownBy(() -> new CreateStoryService(access, provisioner, boardRepository, storyRepository, new ActivityLog(activityRepository), TestEvents.silent())
                .execute(command))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(boardRepository, never()).allocateStoryNumber(any());
        verify(storyRepository, never()).save(any());
    }

    @Test
    void listNormalizesTheFiltersAndAppliesTheDefaults() {
        asMember();
        UUID column = UUID.randomUUID();
        PageResult<UserStory> page = new PageResult<>(List.of(), 0, 20, 0);
        when(storyRepository.search(any())).thenReturn(page);
        ListStoriesService service = new ListStoriesService(access, storyRepository);

        assertThat(service.execute(new ListStoriesQuery(
                userId, workspace.getId(), "  OAuth  ", List.of(" Frontend ", "frontend", " "),
                List.of(StoryPriority.HIGH, StoryPriority.HIGH), List.of(column), null, null, null, null, null, null, null, null
        ))).isSameAs(page);

        ArgumentCaptor<StorySearchCriteria> criteria = ArgumentCaptor.forClass(StorySearchCriteria.class);
        verify(storyRepository).search(criteria.capture());
        assertThat(criteria.getValue()).isEqualTo(new StorySearchCriteria(
                workspace.getId(), "oauth", Set.of("frontend"), Set.of(StoryPriority.HIGH), Set.of(column), Set.of(),
                false, Set.of(), false, StorySort.NUMBER, SortDirection.DESC, 0, 20
        ));
    }

    @Test
    void listTreatsABlankTextAsNoTextAndKeepsTheRequestedPage() {
        asMember();
        when(storyRepository.search(any())).thenReturn(new PageResult<>(List.of(), 2, 5, 0));
        ListStoriesService service = new ListStoriesService(access, storyRepository);

        service.execute(new ListStoriesQuery(
                userId, workspace.getId(), "   ", null, null, null, null, true, null, null, StorySort.PRIORITY, SortDirection.ASC, 2, 5
        ));

        ArgumentCaptor<StorySearchCriteria> criteria = ArgumentCaptor.forClass(StorySearchCriteria.class);
        verify(storyRepository).search(criteria.capture());
        assertThat(criteria.getValue().text()).isNull();
        assertThat(criteria.getValue().unassigned()).isTrue();
        assertThat(criteria.getValue().sort()).isEqualTo(StorySort.PRIORITY);
        assertThat(criteria.getValue().direction()).isEqualTo(SortDirection.ASC);
        assertThat(criteria.getValue().offset()).isEqualTo(10);
    }

    @Test
    void getFindsByKeyIgnoringCaseAndReportsMissingOnes() {
        asMember();
        UserStory story = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 7, "a");
        when(storyRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-7")).thenReturn(Optional.of(story));
        when(storyRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-8")).thenReturn(Optional.empty());
        GetStoryService service = new GetStoryService(access, storyRepository);

        assertThat(service.execute(new GetStoryQuery(userId, workspace.getId(), "pru-7"))).isSameAs(story);
        assertThatThrownBy(() -> service.execute(new GetStoryQuery(userId, workspace.getId(), "pru-8")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private UpdateStoryService updateService(TestEvents events) {
        return new UpdateStoryService(lookup, storyRepository, new ActivityLog(activityRepository), mock(EvidenceRepositoryPort.class),
                events.using(storyRepository, mock(SubtaskRepositoryPort.class)));
    }

    private UserStory storedAt(long version) {
        UserStory story = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 1, "a").withVersion(version);
        when(storyRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-1")).thenReturn(Optional.of(story));
        return story;
    }

    private UpdateStoryCommand editingFrom(Long version, String title) {
        return new UpdateStoryCommand(userId, workspace.getId(), "PRU-1", title, null, StoryPriority.MEDIUM, null, List.of(), List.of(), version);
    }

    @Test
    void anEditFromTheCurrentVersionIsAppliedAndPublishedWithTheNewVersion() {
        asMember();
        UserStory story = storedAt(4);
        when(storyRepository.save(story)).thenAnswer(call -> story.withVersion(5L));
        TestEvents events = new TestEvents();

        updateService(events).execute(editingFrom(4L, "Renamed"));

        assertThat(story.getTitle()).isEqualTo("Renamed");
        assertThat(events.all()).extracting(event -> ((BoardPayloads.StoryChanged) event.payload()).version()).containsExactly(5L);
    }

    @Test
    void anEditFromAnOutdatedVersionWritesNothingAndAnswersWithTheStoryAsItIsNow() {
        asMember();
        UserStory story = storedAt(5);
        TestEvents events = new TestEvents();

        assertThatThrownBy(() -> updateService(events).execute(editingFrom(4L, "Mine")))
                .isInstanceOfSatisfying(StoryVersionConflictException.class, conflict -> {
                    assertThat(conflict.getCurrent()).isSameAs(story);
                    assertThat(conflict.getConflicts()).isEmpty();
                });

        assertThat(story.getTitle()).isNotEqualTo("Mine");
        verify(storyRepository, never()).save(any(UserStory.class));
        verify(activityRepository, never()).save(any());
        assertThat(events.all()).isEmpty();
    }

    @Test
    void losingTheRaceAtSavingReadsTheStoryAgainAndEndsInAConflictWithTheLatestState() {
        asMember();
        UserStory first = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 1, "a").withVersion(4L);
        UserStory second = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 1, "a").withVersion(5L);
        when(storyRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-1")).thenReturn(Optional.of(first), Optional.of(second));
        when(storyRepository.save(first)).thenThrow(new StoryChangedException());
        TestEvents events = new TestEvents();

        assertThatThrownBy(() -> updateService(events).execute(editingFrom(4L, "Mine")))
                .isInstanceOfSatisfying(StoryVersionConflictException.class, conflict -> assertThat(conflict.getCurrent()).isSameAs(second));

        verify(storyRepository, never()).save(second);
        assertThat(events.all()).isEmpty();
        verify(activityRepository, never()).save(any());
    }

    private UserStory theirsAt(long version, String title, StoryPriority priority) {
        UserStory story = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 1, "a").withVersion(version);
        story.update(title, "Original text", priority, 3, List.of("api"), List.of());
        when(storyRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-1")).thenReturn(Optional.of(story));
        return story;
    }

    /** The edit of someone who opened the story at version 4, when it was "Original" with MEDIUM priority. */
    private UpdateStoryCommand fromVersion4(String title, StoryPriority priority) {
        return new UpdateStoryCommand(userId, workspace.getId(), "PRU-1", title, "Original text", priority, 3, List.of("api"), List.of(), 4L,
                new UpdateStoryCommand.Base("Original", "Original text", StoryPriority.MEDIUM, 3, List.of("api"), List.of()));
    }

    @Test
    void anOutdatedEditThatTouchedOtherFieldsThanTheirsIsMergedAndOnlyItsFieldsAreRecorded() {
        asMember();
        UserStory story = theirsAt(5, "Theirs", StoryPriority.MEDIUM);
        when(storyRepository.save(story)).thenAnswer(call -> story.withVersion(6L));
        TestEvents events = new TestEvents();

        updateService(events).execute(fromVersion4("Original", StoryPriority.HIGH));

        assertThat(story.getTitle()).isEqualTo("Theirs");
        assertThat(story.getPriority()).isEqualTo(StoryPriority.HIGH);
        org.mockito.ArgumentCaptor<Activity> recorded = org.mockito.ArgumentCaptor.forClass(Activity.class);
        verify(activityRepository).save(recorded.capture());
        assertThat(recorded.getValue().toValue()).isEqualTo("priority");
        assertThat(events.all()).extracting(event -> ((BoardPayloads.StoryChanged) event.payload()).changed()).containsExactly(List.of("priority"));
    }

    @Test
    void anOutdatedEditOfTheSameFieldIsRefusedWithTheThreeValuesAndWritesNothing() {
        asMember();
        UserStory story = theirsAt(5, "Theirs", StoryPriority.MEDIUM);
        TestEvents events = new TestEvents();

        assertThatThrownBy(() -> updateService(events).execute(fromVersion4("Mine", StoryPriority.HIGH)))
                .isInstanceOfSatisfying(StoryVersionConflictException.class, conflict -> {
                    assertThat(conflict.getCurrent()).isSameAs(story);
                    assertThat(conflict.getConflicts()).containsExactly(new StoryMerge.Conflict("title", "Original", "Theirs", "Mine"));
                });

        assertThat(story.getTitle()).isEqualTo("Theirs");
        assertThat(story.getPriority()).isEqualTo(StoryPriority.MEDIUM);
        verify(storyRepository, never()).save(any(UserStory.class));
        verify(activityRepository, never()).save(any());
        assertThat(events.all()).isEmpty();
    }

    @Test
    void aMergeThatAddsNothingWritesAndPublishesNothing() {
        asMember();
        UserStory story = theirsAt(5, "Theirs", StoryPriority.MEDIUM);
        TestEvents events = new TestEvents();

        UserStory result = updateService(events).execute(fromVersion4("Original", StoryPriority.MEDIUM));

        assertThat(result).isSameAs(story);
        verify(storyRepository, never()).save(any(UserStory.class));
        assertThat(events.all()).isEmpty();
    }

    @Test
    void losingTheRaceWhileSavingAMergeMergesAgainAgainstTheLatestStory() {
        asMember();
        UserStory first = theirsAt(5, "Theirs", StoryPriority.MEDIUM);
        UserStory second = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 1, "a").withVersion(6L);
        second.update("Original", "Original text", StoryPriority.MEDIUM, 8, List.of("api"), List.of());
        when(storyRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-1")).thenReturn(Optional.of(first), Optional.of(second));
        when(storyRepository.save(first)).thenThrow(new StoryChangedException());
        when(storyRepository.save(second)).thenAnswer(call -> second.withVersion(7L));

        updateService(new TestEvents()).execute(fromVersion4("Original", StoryPriority.HIGH));

        assertThat(second.getPriority()).isEqualTo(StoryPriority.HIGH);
        assertThat(second.getStoryPoints()).isEqualTo(8);
        assertThat(second.getTitle()).isEqualTo("Original");
    }

    @Test
    void anItemTheEditorKeptKeepsItsIdWhenTheMergeAddsAnotherOneOfTheirs() {
        asMember();
        ChecklistItem mine = ChecklistItem.create("mine", false);
        UserStory story = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 1, "a").withVersion(5L);
        story.update("T", null, StoryPriority.MEDIUM, null, List.of(), List.of(mine, ChecklistItem.create("theirs", false)));
        when(storyRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-1")).thenReturn(Optional.of(story));
        when(storyRepository.save(story)).thenAnswer(call -> story.withVersion(6L));
        UpdateStoryCommand command = new UpdateStoryCommand(userId, workspace.getId(), "PRU-1", "Retitled", null, StoryPriority.MEDIUM, null, List.of(),
                List.of(new ChecklistInput(mine.id(), "mine", false)), 4L,
                new UpdateStoryCommand.Base("T", null, StoryPriority.MEDIUM, null, List.of(), List.of(new ChecklistInput(mine.id(), "mine", false))));

        updateService(new TestEvents()).execute(command);

        assertThat(story.getTitle()).isEqualTo("Retitled");
        assertThat(story.getAcceptanceCriteria()).extracting(ChecklistItem::text).containsExactly("mine", "theirs");
        assertThat(story.getAcceptanceCriteria().get(0).id()).isEqualTo(mine.id());
    }

    @Test
    void aStrangerCannotEditEvenWithTheRightVersion() {
        asMember();
        UpdateStoryCommand stranger = new UpdateStoryCommand(UUID.randomUUID(), workspace.getId(), "PRU-1", "X", null, null, null, List.of(), List.of(), 1L);

        assertThatThrownBy(() -> updateService(new TestEvents()).execute(stranger)).isInstanceOf(ResourceNotFoundException.class);
        verify(storyRepository, never()).save(any(UserStory.class));
    }

    @Test
    void updateKeepsKnownChecklistIdsAndDropsMissingItems() {
        asMember();
        UserStory story = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 1, "a");
        ChecklistItem kept = ChecklistItem.create("keep", false);
        ChecklistItem removed = ChecklistItem.create("remove", false);
        story.update("T", null, StoryPriority.LOW, null, List.of(), List.of(kept, removed));
        when(storyRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-1")).thenReturn(Optional.of(story));
        when(storyRepository.save(story)).thenReturn(story);

        new UpdateStoryService(lookup, storyRepository, new ActivityLog(activityRepository), mock(EvidenceRepositoryPort.class), TestEvents.silent()).execute(new UpdateStoryCommand(
                userId,
                workspace.getId(),
                "PRU-1",
                " New title ",
                "",
                StoryPriority.URGENT,
                8,
                List.of("x"),
                List.of(new ChecklistInput(kept.id(), "keep edited", true), new ChecklistInput(UUID.randomUUID(), "new", false)),
                null
        ));

        assertThat(story.getTitle()).isEqualTo("New title");
        assertThat(story.getDescription()).isNull();
        assertThat(story.getPriority()).isEqualTo(StoryPriority.URGENT);
        assertThat(story.getAcceptanceCriteria()).hasSize(2);
        assertThat(story.getAcceptanceCriteria().get(0)).isEqualTo(new ChecklistItem(kept.id(), "keep edited", true));
        assertThat(story.getAcceptanceCriteria()).extracting(ChecklistItem::id).doesNotContain(removed.id());
    }

    @Test
    void tickingAnItemSavesTheStoryAndAnUnknownItemIsNotFound() {
        asMember();
        UserStory story = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 1, "a");
        ChecklistItem item = ChecklistItem.create("x", false);
        story.update("T", null, StoryPriority.LOW, null, List.of(), List.of(item));
        when(storyRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-1")).thenReturn(Optional.of(story));
        when(storyRepository.save(story)).thenReturn(story);
        SetChecklistItemDoneService service = new SetChecklistItemDoneService(lookup, storyRepository, TestEvents.silent());

        service.execute(new SetChecklistItemDoneCommand(userId, workspace.getId(), "PRU-1", item.id(), true));

        assertThat(story.getAcceptanceCriteria().get(0).done()).isTrue();
        assertThatThrownBy(() -> service.execute(
                new SetChecklistItemDoneCommand(userId, workspace.getId(), "PRU-1", UUID.randomUUID(), true)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteRemovesByIdAndStrangersCannotReachTheStory() {
        asMember();
        UserStory story = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 1, "a");
        when(storyRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-1")).thenReturn(Optional.of(story));
        DeleteStoryService service = new DeleteStoryService(lookup, storyRepository, mock(EvidenceRepositoryPort.class), mock(EvidenceStoragePort.class), TestEvents.silent());

        service.execute(new DeleteStoryCommand(userId, workspace.getId(), "pru-1"));

        ArgumentCaptor<UUID> deleted = ArgumentCaptor.forClass(UUID.class);
        verify(storyRepository).deleteById(deleted.capture());
        assertThat(deleted.getValue()).isEqualTo(story.getId());
        assertThatThrownBy(() -> service.execute(new DeleteStoryCommand(UUID.randomUUID(), workspace.getId(), "PRU-1")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void creatingAStoryLeavesAHistoryEntryByTheUser() {
        asMember();
        when(boardRepository.findByWorkspaceId(workspace.getId())).thenReturn(Optional.of(board));
        when(boardRepository.allocateStoryNumber(workspace.getId())).thenReturn(2);
        when(storyRepository.findAllByColumnId(BoardFixtures.column(board, ColumnKind.TODO).getId())).thenReturn(List.of());
        when(storyRepository.save(any(UserStory.class))).thenAnswer(call -> call.getArgument(0));

        UserStory created = new CreateStoryService(access, provisioner, boardRepository, storyRepository, new ActivityLog(activityRepository), TestEvents.silent())
                .execute(create("Reset", null));

        ArgumentCaptor<Activity> saved = ArgumentCaptor.forClass(Activity.class);
        verify(activityRepository).save(saved.capture());
        assertThat(saved.getValue().type()).isEqualTo(ActivityType.STORY_CREATED);
        assertThat(saved.getValue().storyId()).isEqualTo(created.getId());
        assertThat(saved.getValue().actorId()).isEqualTo(userId);
        assertThat(saved.getValue().toValue()).isEqualTo("Reset");
    }

    private UpdateStoryCommand editing(String title, StoryPriority priority) {
        return new UpdateStoryCommand(userId, workspace.getId(), "PRU-1", title, null, priority, null, List.of(), List.of(), null);
    }

    @Test
    void anUpdateRecordsWhichFieldsItChangedAndNothingElse() {
        asMember();
        UserStory story = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 1, "a");
        story.update("Old", null, StoryPriority.LOW, null, List.of(), List.of());
        when(storyRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-1")).thenReturn(Optional.of(story));
        when(storyRepository.save(story)).thenReturn(story);

        new UpdateStoryService(lookup, storyRepository, new ActivityLog(activityRepository), mock(EvidenceRepositoryPort.class), TestEvents.silent()).execute(editing("New", StoryPriority.HIGH));

        ArgumentCaptor<Activity> saved = ArgumentCaptor.forClass(Activity.class);
        verify(activityRepository, org.mockito.Mockito.times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(Activity::type).containsExactly(ActivityType.STORY_UPDATED, ActivityType.STORY_RENAMED);
        assertThat(saved.getAllValues().get(0).toValue()).isEqualTo("priority");
        assertThat(saved.getAllValues()).extracting(Activity::actorId).containsOnly(userId);
    }

    @Test
    void renamingAStoryRecordsTheOldAndTheNewTitleAsAnEntryOfItsOwn() {
        asMember();
        UserStory story = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 1, "a");
        story.update("Old title", null, StoryPriority.LOW, null, List.of(), List.of());
        when(storyRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-1")).thenReturn(Optional.of(story));
        when(storyRepository.save(story)).thenReturn(story);

        new UpdateStoryService(lookup, storyRepository, new ActivityLog(activityRepository), mock(EvidenceRepositoryPort.class), TestEvents.silent())
                .execute(new UpdateStoryCommand(userId, workspace.getId(), "PRU-1", "  New title  ", null, StoryPriority.LOW, null,
                        List.of(), List.of(), null, null, io.github.arthursouto.prumo.domain.model.story.ChangeSource.AGENT));

        ArgumentCaptor<Activity> saved = ArgumentCaptor.forClass(Activity.class);
        verify(activityRepository).save(saved.capture());
        assertThat(saved.getValue().type()).isEqualTo(ActivityType.STORY_RENAMED);
        assertThat(saved.getValue().fromValue()).isEqualTo("Old title");
        assertThat(saved.getValue().toValue()).isEqualTo("New title");
        assertThat(saved.getValue().source()).isEqualTo(io.github.arthursouto.prumo.domain.model.story.ChangeSource.AGENT);
    }

    private List<Activity> pointsEdit(Integer before, Integer after, String title) {
        asMember();
        UserStory story = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 1, "a");
        story.update("Same", null, StoryPriority.LOW, before, List.of(), List.of());
        when(storyRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-1")).thenReturn(Optional.of(story));
        when(storyRepository.save(story)).thenReturn(story);

        new UpdateStoryService(lookup, storyRepository, new ActivityLog(activityRepository), mock(EvidenceRepositoryPort.class), TestEvents.silent()).execute(
                new UpdateStoryCommand(userId, workspace.getId(), "PRU-1", title, null, StoryPriority.LOW, after, List.of(), List.of(), null));

        ArgumentCaptor<Activity> saved = ArgumentCaptor.forClass(Activity.class);
        verify(activityRepository, org.mockito.Mockito.atLeast(0)).save(saved.capture());
        return saved.getAllValues();
    }

    @Test
    void changingThePointsRecordsTheOldAndTheNewValue() {
        List<Activity> entries = pointsEdit(3, 5, "Same");

        assertThat(entries).hasSize(1);
        assertThat(entries.get(0).type()).isEqualTo(ActivityType.STORY_POINTS_CHANGED);
        assertThat(entries.get(0).fromValue()).isEqualTo("3");
        assertThat(entries.get(0).toValue()).isEqualTo("5");
        assertThat(entries.get(0).actorId()).isEqualTo(userId);
    }

    @Test
    void settingAndClearingThePointsLeaveTheOtherSideEmpty() {
        Activity set = pointsEdit(null, 8, "Same").get(0);
        assertThat(set.fromValue()).isNull();
        assertThat(set.toValue()).isEqualTo("8");

        org.mockito.Mockito.clearInvocations(activityRepository);
        Activity cleared = pointsEdit(8, null, "Same").get(0);
        assertThat(cleared.fromValue()).isEqualTo("8");
        assertThat(cleared.toValue()).isNull();
    }

    @Test
    void editingTheTitleAndThePointsTogetherWritesTwoEntriesWithoutNamingEitherTwice() {
        List<Activity> entries = pointsEdit(3, 5, "Renamed");

        assertThat(entries).extracting(Activity::type).containsExactly(ActivityType.STORY_RENAMED, ActivityType.STORY_POINTS_CHANGED);
        assertThat(entries.get(0).toValue()).isEqualTo("Renamed");
    }

    @Test
    void leavingThePointsAloneRecordsNoPointsEntry() {
        assertThat(pointsEdit(3, 3, "Renamed")).extracting(Activity::type).containsExactly(ActivityType.STORY_RENAMED);
        org.mockito.Mockito.clearInvocations(activityRepository);
        assertThat(pointsEdit(null, null, "Same")).isEmpty();
    }

    @Test
    void savingWithoutChangingAnythingLeavesNoHistory() {
        asMember();
        UserStory story = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 1, "a");
        story.update("Same", null, StoryPriority.LOW, null, List.of(), List.of());
        when(storyRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-1")).thenReturn(Optional.of(story));
        when(storyRepository.save(story)).thenReturn(story);

        new UpdateStoryService(lookup, storyRepository, new ActivityLog(activityRepository), mock(EvidenceRepositoryPort.class), TestEvents.silent()).execute(editing("Same", StoryPriority.LOW));

        verify(activityRepository, never()).save(any());
    }
}
