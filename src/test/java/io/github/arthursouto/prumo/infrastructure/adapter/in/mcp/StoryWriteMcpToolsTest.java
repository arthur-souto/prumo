package io.github.arthursouto.prumo.infrastructure.adapter.in.mcp;

import io.github.arthursouto.prumo.application.port.in.AddCommentUseCase;
import io.github.arthursouto.prumo.application.port.in.ChangeSubtaskStatusUseCase;
import io.github.arthursouto.prumo.application.port.in.CreateSubtaskUseCase;
import io.github.arthursouto.prumo.application.port.in.MoveStoryUseCase;
import io.github.arthursouto.prumo.application.port.in.SetChecklistItemDoneUseCase;
import io.github.arthursouto.prumo.application.port.in.command.AddCommentCommand;
import io.github.arthursouto.prumo.application.port.in.command.ChangeSubtaskStatusCommand;
import io.github.arthursouto.prumo.application.port.in.command.CreateSubtaskCommand;
import io.github.arthursouto.prumo.application.port.in.command.MoveStoryCommand;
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
        tools = new StoryWriteMcpTools(moveStory, setChecklistItemDone, changeSubtaskStatus, createSubtask, addComment);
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
