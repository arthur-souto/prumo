package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.command.AddCommentCommand;
import io.github.arthursouto.prumo.application.port.in.command.AssignStoryCommand;
import io.github.arthursouto.prumo.application.port.in.command.ChangeSubtaskStatusCommand;
import io.github.arthursouto.prumo.application.port.in.command.CreateColumnCommand;
import io.github.arthursouto.prumo.application.port.in.command.CreateStoryCommand;
import io.github.arthursouto.prumo.application.port.in.command.DeleteCommentCommand;
import io.github.arthursouto.prumo.application.port.in.command.DeleteStoryCommand;
import io.github.arthursouto.prumo.application.port.in.command.MoveStoryCommand;
import io.github.arthursouto.prumo.application.port.in.command.RemoveWorkspaceMemberCommand;
import io.github.arthursouto.prumo.application.port.in.command.UpdateStoryCommand;
import io.github.arthursouto.prumo.application.port.out.ActivityRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.BoardRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.CommentRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.SubtaskRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceEventPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.realtime.BoardPayloads;
import io.github.arthursouto.prumo.application.port.out.realtime.EventActor;
import io.github.arthursouto.prumo.application.port.out.realtime.WorkspaceEvent;
import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.model.board.Board;
import io.github.arthursouto.prumo.domain.model.board.ColumnKind;
import io.github.arthursouto.prumo.domain.model.comment.Comment;
import io.github.arthursouto.prumo.domain.model.story.ChangeSource;
import io.github.arthursouto.prumo.domain.model.story.Subtask;
import io.github.arthursouto.prumo.domain.model.story.SubtaskProgress;
import io.github.arthursouto.prumo.domain.model.story.SubtaskStatus;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.github.arthursouto.prumo.domain.model.user.User;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** What each kind of change publishes on the live board, from the use cases. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LiveBoardEventsTest {

    @Mock
    private WorkspaceRepositoryPort workspaceRepository;

    @Mock
    private BoardRepositoryPort boardRepository;

    @Mock
    private StoryRepositoryPort storyRepository;

    @Mock
    private SubtaskRepositoryPort subtaskRepository;

    @Mock
    private CommentRepositoryPort commentRepository;

    @Mock
    private ActivityRepositoryPort activityRepository;

    @Mock
    private UserRepositoryPort userRepository;

    private final UUID userId = UUID.randomUUID();
    private final TestEvents published = new TestEvents();
    private Workspace workspace;
    private Board board;
    private WorkspaceAccess access;
    private BoardProvisioner provisioner;
    private StoryLookup stories;
    private WorkspaceEvents events;
    private UserStory story;

    @BeforeEach
    void setUp() {
        workspace = BoardFixtures.workspaceWith(userId);
        board = BoardFixtures.boardFor(workspace);
        access = new WorkspaceAccess(workspaceRepository);
        provisioner = new BoardProvisioner(boardRepository);
        stories = new StoryLookup(access, storyRepository);
        events = published.using(storyRepository, subtaskRepository);
        story = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.TODO), 1, "M");

        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));
        when(boardRepository.findByWorkspaceId(workspace.getId())).thenReturn(Optional.of(board));
        when(boardRepository.save(any(Board.class))).thenAnswer(call -> call.getArgument(0));
        when(storyRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-1")).thenReturn(Optional.of(story));
        when(storyRepository.findById(story.getId())).thenReturn(Optional.of(story));
        when(storyRepository.save(any(UserStory.class))).thenAnswer(call -> call.getArgument(0));
        when(storyRepository.saveAll(anyList())).thenAnswer(call -> call.getArgument(0));
        when(subtaskRepository.save(any(Subtask.class))).thenAnswer(call -> call.getArgument(0));
        when(commentRepository.save(any(Comment.class))).thenAnswer(call -> call.getArgument(0));
    }

    private EventActor me() {
        return new EventActor(userId, ChangeSource.USER);
    }

    @Test
    void aCreatedStoryIsAnnouncedByIdAndKey() {
        when(boardRepository.allocateStoryNumber(workspace.getId())).thenReturn(2);

        UserStory created = new CreateStoryService(access, provisioner, boardRepository, storyRepository,
                new ActivityLog(activityRepository), events)
                .execute(new CreateStoryCommand(userId, workspace.getId(), "New", null, null, null, List.of(), List.of(), null));

        assertThat(published.workspaces).containsExactly(workspace.getId());
        assertThat(published.all()).containsExactly(new WorkspaceEvent(BoardPayloads.STORY_CREATED, me(),
                new BoardPayloads.StoryChanged(created.getId(), "PRU-2", List.of())));
    }

    @Test
    void anUpdateNamesTheFieldsItChangedAndNoChangePublishesNothing() {
        UpdateStoryService service = new UpdateStoryService(stories, storyRepository, new ActivityLog(activityRepository),
                mock(io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort.class), events);

        service.execute(new UpdateStoryCommand(userId, workspace.getId(), "PRU-1", "Renamed", null, null, 5, List.of(), List.of(), null));
        service.execute(new UpdateStoryCommand(userId, workspace.getId(), "PRU-1", "Renamed", null, null, 5, List.of(), List.of(), null));

        assertThat(published.all()).containsExactly(new WorkspaceEvent(BoardPayloads.STORY_UPDATED, me(),
                new BoardPayloads.StoryChanged(story.getId(), "PRU-1", List.of("title", "points"))));
    }

    @Test
    void aMoveCarriesTheColumnsAndTheStoryRightAboveIt() {
        UUID todo = story.getColumnId();
        UUID progress = BoardFixtures.column(board, ColumnKind.IN_PROGRESS).getId();
        UserStory first = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.IN_PROGRESS), 7, "C");
        UserStory second = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.IN_PROGRESS), 8, "T");
        when(storyRepository.findAllByColumnId(progress)).thenReturn(List.of(first, second));
        MoveStoryService service = new MoveStoryService(access, provisioner, stories, storyRepository, new ActivityLog(activityRepository), events);

        service.execute(new MoveStoryCommand(userId, workspace.getId(), "PRU-1", progress, first.getId(), second.getId()));
        service.execute(new MoveStoryCommand(userId, workspace.getId(), "PRU-1", progress, null, first.getId()));

        assertThat(published.all()).containsExactly(
                new WorkspaceEvent(BoardPayloads.STORY_MOVED, me(),
                        new BoardPayloads.StoryMoved(story.getId(), "PRU-1", todo, progress, first.getId(), ChangeSource.USER)),
                new WorkspaceEvent(BoardPayloads.STORY_MOVED, me(),
                        new BoardPayloads.StoryMoved(story.getId(), "PRU-1", progress, progress, null, ChangeSource.USER)));
    }

    @Test
    void aMoveThatFailsPublishesNothing() {
        UUID progress = BoardFixtures.column(board, ColumnKind.IN_PROGRESS).getId();
        when(storyRepository.findAllByColumnId(progress)).thenReturn(List.of());
        MoveStoryService service = new MoveStoryService(access, provisioner, stories, storyRepository, new ActivityLog(activityRepository), events);

        assertThatThrownBy(() -> service.execute(new MoveStoryCommand(userId, workspace.getId(), "PRU-1", progress, UUID.randomUUID(), null)))
                .isInstanceOf(BusinessRuleException.class);

        assertThat(published.batches).isEmpty();
    }

    @Test
    void aDeletedStoryIsAnnouncedAfterTheDeletion() {
        WorkspaceEventPort port = mock(WorkspaceEventPort.class);
        io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort evidences =
                mock(io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort.class);

        new DeleteStoryService(stories, storyRepository, evidences,
                mock(io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort.class),
                new WorkspaceEvents(port, storyRepository, subtaskRepository))
                .execute(new DeleteStoryCommand(userId, workspace.getId(), "PRU-1"));

        InOrder order = inOrder(storyRepository, port);
        order.verify(storyRepository).deleteById(story.getId());
        order.verify(port).publish(workspace.getId(), List.of(new WorkspaceEvent(BoardPayloads.STORY_DELETED, me(),
                new BoardPayloads.StoryDeleted(story.getId(), "PRU-1"))));
    }

    @Test
    void assigningAnnouncesTheAssigneeOnlyWhenItChanged() {
        AssignStoryService service = new AssignStoryService(stories, access, storyRepository, new ActivityLog(activityRepository), events);

        service.execute(new AssignStoryCommand(userId, workspace.getId(), "PRU-1", userId));
        service.execute(new AssignStoryCommand(userId, workspace.getId(), "PRU-1", userId));

        assertThat(published.all()).containsExactly(new WorkspaceEvent(BoardPayloads.STORY_UPDATED, me(),
                new BoardPayloads.StoryChanged(story.getId(), "PRU-1", List.of("assignee"))));
    }

    @Test
    void finishingTheLastSubtaskAnnouncesTheSubtaskWithItsProgressThenTheStoryMovingToDone() {
        board.setConsolidateStories(true);
        Subtask subtask = Subtask.create(story.getId(), workspace.getId(), 2, "PRU-2", "Task", null, 0);
        UserStory doneAlready = BoardFixtures.story(workspace, BoardFixtures.column(board, ColumnKind.DONE), 9, "D");
        UUID done = doneAlready.getColumnId();
        when(subtaskRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-2")).thenReturn(Optional.of(subtask));
        when(subtaskRepository.findAllByStoryId(story.getId())).thenReturn(List.of(subtask));
        when(storyRepository.findAllByColumnId(done)).thenReturn(List.of(doneAlready));
        when(subtaskRepository.progressByStoryIds(List.of(story.getId()))).thenReturn(Map.of(story.getId(), new SubtaskProgress(1, 1)));
        SubtaskLookup lookup = new SubtaskLookup(access, subtaskRepository, storyRepository);
        UUID todo = story.getColumnId();

        new ChangeSubtaskStatusService(lookup, provisioner, new SubtaskWorkflow(subtaskRepository, storyRepository, new ActivityLog(activityRepository)), events)
                .execute(new ChangeSubtaskStatusCommand(userId, workspace.getId(), "PRU-2", SubtaskStatus.DONE));

        assertThat(published.batches).hasSize(1);
        assertThat(published.all()).containsExactly(
                new WorkspaceEvent(BoardPayloads.SUBTASK_UPDATED, me(), new BoardPayloads.SubtaskChanged(subtask.getId(), "PRU-2",
                        story.getId(), "PRU-1", List.of("status"), new BoardPayloads.Progress(1, 1))),
                new WorkspaceEvent(BoardPayloads.STORY_MOVED, me(), new BoardPayloads.StoryMoved(story.getId(), "PRU-1", todo, done,
                        doneAlready.getId(), ChangeSource.USER)));
    }

    @Test
    void aNewCommentCarriesWhatTheCommentsListShowsAndADeletedOneOnlyItsIds() {
        User author = User.registerExternal("Ana", "ana@example.com", null);
        when(userRepository.findById(userId)).thenReturn(Optional.of(author));
        CommentAuthors authors = new CommentAuthors(userRepository);

        var view = new AddCommentService(stories, new SubtaskLookup(access, subtaskRepository, storyRepository), commentRepository, authors, events)
                .execute(new AddCommentCommand(userId, workspace.getId(), "PRU-1", null, "  Looks good  "));
        Comment comment = view.comment();
        when(commentRepository.findById(comment.getId())).thenReturn(Optional.of(comment));
        new DeleteCommentService(new CommentAccess(access, commentRepository), commentRepository, events)
                .execute(new DeleteCommentCommand(userId, workspace.getId(), comment.getId()));

        WorkspaceEvent created = published.all().get(0);
        assertThat(created.type()).isEqualTo(BoardPayloads.COMMENT_CREATED);
        assertThat(created.payload()).isEqualTo(new BoardPayloads.CommentChanged(comment.getId(), "PRU-1", null,
                new BoardPayloads.CommentData(comment.getId(), userId, "Ana", null, null, "Looks good", comment.getCreatedAt(), null)));
        assertThat(created.compact()).isEqualTo(new BoardPayloads.CommentChanged(comment.getId(), "PRU-1", null, null));
        assertThat(published.all().get(1)).isEqualTo(new WorkspaceEvent(BoardPayloads.COMMENT_DELETED, me(),
                new BoardPayloads.CommentChanged(comment.getId(), "PRU-1", null, null)));
        assertThat(published.all().toString()).doesNotContain("ana@example.com");
    }

    @Test
    void columnChangesAskForABoardReload() {
        new CreateColumnService(access, provisioner, boardRepository, events)
                .execute(new CreateColumnCommand(userId, workspace.getId(), "QA"));

        assertThat(published.all()).containsExactly(new WorkspaceEvent(BoardPayloads.BOARD_CHANGED, me(),
                new BoardPayloads.BoardChanged(BoardPayloads.COLUMNS)));
    }

    @Test
    void aRemovedMembersStoriesAreAnnouncedOnlyAfterTheirStreamsAreClosed() {
        UUID memberId = UUID.randomUUID();
        Workspace withMember = BoardFixtures.workspaceWithMember(userId, memberId);
        when(workspaceRepository.findById(withMember.getId())).thenReturn(Optional.of(withMember));
        when(workspaceRepository.removeMember(eq(withMember.getId()), eq(memberId), any())).thenReturn(List.of(story.getId()));
        Presences presences = mock(Presences.class);
        WorkspaceEventPort port = mock(WorkspaceEventPort.class);

        new RemoveWorkspaceMemberService(new WorkspaceAccess(workspaceRepository), workspaceRepository, presences,
                new WorkspaceEvents(port, storyRepository, subtaskRepository))
                .execute(new RemoveWorkspaceMemberCommand(userId, withMember.getId(), memberId));

        InOrder order = inOrder(presences, port);
        order.verify(presences).evict(withMember.getId(), memberId);
        order.verify(port).publish(withMember.getId(), List.of(new WorkspaceEvent(BoardPayloads.STORY_UPDATED, me(),
                new BoardPayloads.StoryChanged(story.getId(), "PRU-1", List.of("assignee")))));
    }
}
