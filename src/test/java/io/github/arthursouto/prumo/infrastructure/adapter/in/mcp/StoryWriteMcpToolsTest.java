package io.github.arthursouto.prumo.infrastructure.adapter.in.mcp;

import io.github.arthursouto.prumo.application.port.in.AddCommentUseCase;
import io.github.arthursouto.prumo.application.port.in.ChangeSubtaskStatusUseCase;
import io.github.arthursouto.prumo.application.port.in.CreateStoryUseCase;
import io.github.arthursouto.prumo.application.port.in.CreateSubtaskUseCase;
import io.github.arthursouto.prumo.application.port.in.MoveStoryUseCase;
import io.github.arthursouto.prumo.application.port.in.RenameStoryUseCase;
import io.github.arthursouto.prumo.application.port.in.SetChecklistItemDoneUseCase;
import io.github.arthursouto.prumo.application.port.in.command.AddCommentCommand;
import io.github.arthursouto.prumo.application.port.in.command.ChangeSubtaskStatusCommand;
import io.github.arthursouto.prumo.application.port.in.command.CreateStoryCommand;
import io.github.arthursouto.prumo.application.port.in.command.CreateSubtaskCommand;
import io.github.arthursouto.prumo.application.port.in.command.MoveStoryCommand;
import io.github.arthursouto.prumo.application.port.in.command.RenameStoryCommand;
import io.github.arthursouto.prumo.application.port.in.command.SetChecklistItemDoneCommand;
import io.github.arthursouto.prumo.application.port.in.result.CommentView;
import io.github.arthursouto.prumo.application.port.in.result.SubtaskView;
import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.model.comment.Comment;
import io.github.arthursouto.prumo.domain.model.story.ChangeSource;
import io.github.arthursouto.prumo.domain.model.story.StoryPriority;
import io.github.arthursouto.prumo.domain.model.story.Subtask;
import io.github.arthursouto.prumo.domain.model.story.SubtaskStatus;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.modelcontextprotocol.common.McpTransportContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.function.ServerRequest;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StoryWriteMcpToolsTest {

    @Mock
    private CreateStoryUseCase createStory;
    @Mock
    private RenameStoryUseCase renameStory;
    @Mock
    private MoveStoryUseCase moveStory;
    @Mock
    private SetChecklistItemDoneUseCase setChecklistItemDone;
    @Mock
    private ChangeSubtaskStatusUseCase changeSubtaskStatus;
    @Mock
    private CreateSubtaskUseCase createSubtask;
    @Mock
    private AddCommentUseCase addComment;

    private final UUID userId = UUID.randomUUID();
    private final UUID workspaceId = UUID.randomUUID();
    private McpTransportContext context;
    private StoryWriteMcpTools tools;

    @BeforeEach
    void setUp() {
        tools = new StoryWriteMcpTools(createStory, renameStory, moveStory, setChecklistItemDone, changeSubtaskStatus,
                createSubtask, addComment);
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken(userId.toString(), "n/a", "SCOPE_WRITE"));
        context = McpCaller.extractor().extract(mock(ServerRequest.class));
        SecurityContextHolder.clearContext();
        lenient().when(changeSubtaskStatus.execute(any())).thenReturn(subtaskView());
        lenient().when(createSubtask.execute(any())).thenReturn(subtaskView());
        lenient().when(addComment.execute(any())).thenReturn(
                new CommentView(Comment.create(workspaceId, UUID.randomUUID(), null, userId, "text"), null, null));
    }

    private SubtaskView subtaskView() {
        Subtask subtask = Subtask.create(UUID.randomUUID(), workspaceId, 13, "PRU-13", "Write the callback", null, 0);

        return new SubtaskView(subtask, "PRU-12", List.of());
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private UserStory storyWithPriority() {
        UserStory story = mock(UserStory.class);
        when(story.getPriority()).thenReturn(StoryPriority.MEDIUM);

        return story;
    }

    @Test
    void aStoryIsCreatedAsTheAgentWithTrimmedTextAndOpenCriteria() {
        UserStory created = mock(UserStory.class);
        when(created.getPriority()).thenReturn(StoryPriority.HIGH);
        when(createStory.execute(any())).thenReturn(created);

        tools.createStory(context, workspaceId, "  Reset the password  ", "  Why  ", StoryPriority.HIGH, 3,
                List.of("It sends an email", "The link expires"));

        ArgumentCaptor<CreateStoryCommand> command = ArgumentCaptor.forClass(CreateStoryCommand.class);
        verify(createStory).execute(command.capture());
        assertThat(command.getValue().userId()).isEqualTo(userId);
        assertThat(command.getValue().title()).isEqualTo("Reset the password");
        assertThat(command.getValue().description()).isEqualTo("Why");
        assertThat(command.getValue().priority()).isEqualTo(StoryPriority.HIGH);
        assertThat(command.getValue().storyPoints()).isEqualTo(3);
        assertThat(command.getValue().columnId()).isNull();
        assertThat(command.getValue().source()).isEqualTo(ChangeSource.AGENT);
        assertThat(command.getValue().acceptanceCriteria()).extracting("text", "done")
                .containsExactly(tuple("It sends an email", false), tuple("The link expires", false));
    }

    @Test
    void aStoryNeedsATitleAndRespectsTheLimitsOfTheApi() {
        List<String> tooMany = java.util.Collections.nCopies(51, "criterion");

        assertThatThrownBy(() -> tools.createStory(context, workspaceId, " ", null, null, null, null))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> tools.createStory(context, workspaceId, "x".repeat(201), null, null, null, null))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> tools.createStory(context, workspaceId, "Title", null, null, 1001, null))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> tools.createStory(context, workspaceId, "Title", null, null, -1, null))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> tools.createStory(context, workspaceId, "Title", null, null, null, tooMany))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> tools.createStory(context, workspaceId, "Title", null, null, null, List.of("ok", "  ")))
                .isInstanceOf(BusinessRuleException.class);
        verifyNoInteractions(createStory);
    }

    @Test
    void renamingChangesOnlyTheTitleAsTheAgent() {
        UserStory renamed = storyWithPriority();
        when(renameStory.execute(any())).thenReturn(renamed);

        tools.renameStory(context, workspaceId, " pru-12 ", "  New title  ");

        verify(renameStory).execute(new RenameStoryCommand(userId, workspaceId, "PRU-12", "New title", ChangeSource.AGENT));
    }

    @Test
    void aNewTitleCannotBeBlankOrLongerThanTwoHundredCharacters() {
        assertThatThrownBy(() -> tools.renameStory(context, workspaceId, "PRU-12", "  "))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> tools.renameStory(context, workspaceId, "PRU-12", "x".repeat(201)))
                .isInstanceOf(BusinessRuleException.class);
        verifyNoInteractions(renameStory);
    }

    @Test
    void movingAStoryAppendsItToTheColumnAsTheAgentOfTheTokenOwner() {
        UUID columnId = UUID.randomUUID();
        UserStory story = mock(UserStory.class);
        when(story.getPriority()).thenReturn(StoryPriority.HIGH);
        when(moveStory.execute(any())).thenReturn(story);

        tools.moveStory(context, workspaceId, " pru-12 ", columnId);

        ArgumentCaptor<MoveStoryCommand> command = ArgumentCaptor.forClass(MoveStoryCommand.class);
        verify(moveStory).execute(command.capture());
        assertThat(command.getValue()).isEqualTo(
                new MoveStoryCommand(userId, workspaceId, "PRU-12", columnId, null, null, ChangeSource.AGENT));
    }

    @Test
    void ticksACriterionAsTheAgent() {
        UUID criterionId = UUID.randomUUID();
        UserStory story = mock(UserStory.class);
        when(setChecklistItemDone.execute(any())).thenReturn(story);

        tools.setCriterionDone(context, workspaceId, "pru-12", criterionId, true);

        verify(setChecklistItemDone).execute(
                new SetChecklistItemDoneCommand(userId, workspaceId, "PRU-12", criterionId, true, ChangeSource.AGENT));
    }

    @Test
    void changingTheStatusOfASubtaskIsDoneAsTheAgent() {
        tools.changeSubtaskStatus(context, workspaceId, "pru-13", McpSubtaskStatus.IN_PROGRESS);

        verify(changeSubtaskStatus).execute(new ChangeSubtaskStatusCommand(
                userId, workspaceId, "PRU-13", SubtaskStatus.IN_PROGRESS, ChangeSource.AGENT));
    }

    @Test
    void aSubtaskIsCreatedWithoutABranchAndWithATrimmedTitle() {
        tools.createSubtask(context, workspaceId, "pru-12", "  Write the callback  ", "   ");

        verify(createSubtask).execute(new CreateSubtaskCommand(
                userId, workspaceId, "PRU-12", "Write the callback", null, false, null, ChangeSource.AGENT));
    }

    @Test
    void aSubtaskNeedsATitleOfAtMostThreeHundredCharacters() {
        assertThatThrownBy(() -> tools.createSubtask(context, workspaceId, "PRU-12", "  ", null))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> tools.createSubtask(context, workspaceId, "PRU-12", "x".repeat(301), null))
                .isInstanceOf(BusinessRuleException.class);
        verifyNoInteractions(createSubtask);
    }

    @Test
    void aCommentOnAStoryGoesWithTheStoryKeyOnly() {
        tools.addComment(context, workspaceId, "pru-12", null, "  Done, see the PR  ");

        verify(addComment).execute(
                new AddCommentCommand(userId, workspaceId, "PRU-12", null, "Done, see the PR", ChangeSource.AGENT));
    }

    @Test
    void aCommentOnASubtaskGoesWithTheSubtaskKeyOnly() {
        tools.addComment(context, workspaceId, " ", "pru-13", "Started");

        verify(addComment).execute(
                new AddCommentCommand(userId, workspaceId, null, "PRU-13", "Started", ChangeSource.AGENT));
    }

    @Test
    void aCommentNeedsExactlyOneKeyAndABody() {
        assertThatThrownBy(() -> tools.addComment(context, workspaceId, null, null, "text"))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> tools.addComment(context, workspaceId, "PRU-12", "PRU-13", "text"))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> tools.addComment(context, workspaceId, "PRU-12", null, " "))
                .isInstanceOf(BusinessRuleException.class);
        verify(addComment, never()).execute(any());
    }

    @Test
    void theUseCaseRunsWithTheScopeOfTheTokenBoundToTheThread() {
        AtomicReference<Object> seen = new AtomicReference<>();
        when(changeSubtaskStatus.execute(any())).thenAnswer(call -> {
            seen.set(McpCaller.boundScope().orElse(null));
            return subtaskView();
        });

        // the tool runs on a thread with an empty security context, as the MCP server may do
        tools.changeSubtaskStatus(context, workspaceId, "PRU-13", McpSubtaskStatus.DONE);

        assertThat(seen.get()).hasToString("WRITE");
    }

    @Test
    void aContextWithoutAScopeReachesTheUseCaseAsRead() {
        AtomicReference<Object> seen = new AtomicReference<>();
        McpTransportContext withoutScope = McpTransportContext.create(
                Map.of("prumo.userId", userId.toString()));
        when(changeSubtaskStatus.execute(any())).thenAnswer(call -> {
            seen.set(McpCaller.boundScope().orElse(null));
            return subtaskView();
        });

        tools.changeSubtaskStatus(withoutScope, workspaceId, "PRU-13", McpSubtaskStatus.DONE);

        assertThat(seen.get()).hasToString("READ");
    }
}
