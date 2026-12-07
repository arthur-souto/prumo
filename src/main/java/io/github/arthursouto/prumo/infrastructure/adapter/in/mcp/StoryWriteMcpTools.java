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
import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.model.story.ChangeSource;
import io.github.arthursouto.prumo.infrastructure.adapter.in.mcp.result.McpComment;
import io.github.arthursouto.prumo.infrastructure.adapter.in.mcp.result.McpCriteria;
import io.github.arthursouto.prumo.infrastructure.adapter.in.mcp.result.McpStory.McpSubtask;
import io.github.arthursouto.prumo.infrastructure.adapter.in.mcp.result.McpStorySummary;
import io.modelcontextprotocol.common.McpTransportContext;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.UUID;

/**
 * Tools that change the board on behalf of an agent. None deletes anything. Every change goes through the same input
 * port as the web app, marked {@link ChangeSource#AGENT}, so the use case decides the permission; the tool only runs it
 * inside {@link McpCaller#call}, which lets the use case see the scope of the token (a READ token is refused there).
 */
@Component
public class StoryWriteMcpTools {

    private static final int TITLE_MAX = 300;
    private static final int TEXT_MAX = 20000;

    private final MoveStoryUseCase moveStory;
    private final SetChecklistItemDoneUseCase setChecklistItemDone;
    private final ChangeSubtaskStatusUseCase changeSubtaskStatus;
    private final CreateSubtaskUseCase createSubtask;
    private final AddCommentUseCase addComment;

    public StoryWriteMcpTools(MoveStoryUseCase moveStory, SetChecklistItemDoneUseCase setChecklistItemDone,
                              ChangeSubtaskStatusUseCase changeSubtaskStatus, CreateSubtaskUseCase createSubtask,
                              AddCommentUseCase addComment) {
        this.moveStory = moveStory;
        this.setChecklistItemDone = setChecklistItemDone;
        this.changeSubtaskStatus = changeSubtaskStatus;
        this.createSubtask = createSubtask;
        this.addComment = addComment;
    }

    @McpTool(name = "move_story",
            description = "Moves a story to the end of a board column, for example to the column of kind IN_PROGRESS when you "
                    + "start it or IN_REVIEW when you open the pull request. Always call get_board first and pick the "
                    + "column by its kind and name: names are set by the team and may be in another language, and the "
                    + "board may have columns of its own (kind CUSTOM), which are valid destinations too. A column id "
                    + "from an earlier call may no longer exist. Moving a story to the column it is already in changes "
                    + "nothing.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = false, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    public McpStorySummary moveStory(McpTransportContext context,
                                     @McpToolParam(description = "Workspace id, from list_workspaces") UUID workspaceId,
                                     @McpToolParam(description = "Story key, such as PRU-12") String key,
                                     @McpToolParam(description = "Destination column id, from get_board") UUID columnId) {
        UUID userId = McpCaller.userId(context);

        return McpStorySummary.from(McpCaller.call(context, () -> moveStory.execute(new MoveStoryCommand(
                userId, workspaceId, key(key), columnId, null, null, ChangeSource.AGENT))));
    }

    @McpTool(name = "set_criterion_done",
            description = "Ticks or unticks one acceptance criterion of a story. Do it when the work for that criterion is "
                    + "finished and checked, not before. Get the criterion id from get_story. Returns every criterion "
                    + "with its state.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = false, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    public McpCriteria setCriterionDone(McpTransportContext context,
                                        @McpToolParam(description = "Workspace id, from list_workspaces") UUID workspaceId,
                                        @McpToolParam(description = "Story key, such as PRU-12") String key,
                                        @McpToolParam(description = "Criterion id, from get_story") UUID criterionId,
                                        @McpToolParam(description = "True when the criterion is met, false to reopen it") boolean done) {
        UUID userId = McpCaller.userId(context);

        return McpCriteria.from(McpCaller.call(context, () -> setChecklistItemDone.execute(new SetChecklistItemDoneCommand(
                userId, workspaceId, key(key), criterionId, done, ChangeSource.AGENT))));
    }

    @McpTool(name = "change_subtask_status",
            description = "Sets the status of a subtask: TO_DO, IN_PROGRESS or DONE. Use IN_PROGRESS when you start it and "
                    + "DONE when it is finished. IN_REVIEW is not available: Prumo sets it when a pull request opens. "
                    + "When the last subtask of a story is DONE, a board that consolidates stories moves the story to Done.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = false, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    public McpSubtask changeSubtaskStatus(McpTransportContext context,
                                          @McpToolParam(description = "Workspace id, from list_workspaces") UUID workspaceId,
                                          @McpToolParam(description = "Subtask key, such as PRU-13") String key,
                                          @McpToolParam(description = "The new status") McpSubtaskStatus status) {
        UUID userId = McpCaller.userId(context);

        return McpSubtask.from(McpCaller.call(context, () -> changeSubtaskStatus.execute(new ChangeSubtaskStatusCommand(
                userId, workspaceId, key(key), status.toDomain(), ChangeSource.AGENT))));
    }

    @McpTool(name = "create_subtask",
            description = "Adds a subtask, in the TO_DO status, to the end of a story, for a step the story needs that is not "
                    + "listed yet. It creates no git branch: use suggest_branch for the name and create the branch yourself.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = false, destructiveHint = false, idempotentHint = false,
                    openWorldHint = false))
    public McpSubtask createSubtask(McpTransportContext context,
                                    @McpToolParam(description = "Workspace id, from list_workspaces") UUID workspaceId,
                                    @McpToolParam(description = "Key of the story, such as PRU-12") String storyKey,
                                    @McpToolParam(description = "Short title of the subtask") String title,
                                    @McpToolParam(description = "What to do, in Markdown", required = false) String description) {
        UUID userId = McpCaller.userId(context);
        String subtaskTitle = text(title, "title", TITLE_MAX, true);
        String subtaskDescription = text(description, "description", TEXT_MAX, false);

        return McpSubtask.from(McpCaller.call(context, () -> createSubtask.execute(new CreateSubtaskCommand(
                userId, workspaceId, key(storyKey), subtaskTitle, subtaskDescription, false, null, ChangeSource.AGENT))));
    }

    @McpTool(name = "add_comment",
            description = "Adds a comment, in Markdown, to a story or to one of its subtasks: give storyKey or subtaskKey, "
                    + "never both. Use it to report what was done or to ask the team something. Comments cannot be edited "
                    + "or removed by an agent, so keep them short and useful.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = false, destructiveHint = false, idempotentHint = false,
                    openWorldHint = false))
    public McpComment addComment(McpTransportContext context,
                                 @McpToolParam(description = "Workspace id, from list_workspaces") UUID workspaceId,
                                 @McpToolParam(description = "Key of the story to comment on, such as PRU-12", required = false) String storyKey,
                                 @McpToolParam(description = "Key of the subtask to comment on, such as PRU-13", required = false) String subtaskKey,
                                 @McpToolParam(description = "The comment, in Markdown") String body) {
        UUID userId = McpCaller.userId(context);
        String commentBody = text(body, "body", TEXT_MAX, true);

        if ((storyKey == null || storyKey.isBlank()) == (subtaskKey == null || subtaskKey.isBlank())) {
            throw new BusinessRuleException("Give either storyKey or subtaskKey, not both and not neither");
        }

        String story = storyKey == null || storyKey.isBlank() ? null : key(storyKey);
        String subtask = subtaskKey == null || subtaskKey.isBlank() ? null : key(subtaskKey);

        return McpComment.from(McpCaller.call(context, () -> addComment.execute(new AddCommentCommand(
                userId, workspaceId, story, subtask, commentBody, ChangeSource.AGENT))));
    }

    private static String key(String key) {
        return key.trim().toUpperCase(Locale.ROOT);
    }

    /** The web app checks these limits in its request records; a tool call does not pass through them. */
    private static String text(String value, String name, int max, boolean required) {
        String stripped = value == null ? "" : value.strip();

        if (stripped.isEmpty()) {
            if (required) {
                throw new BusinessRuleException("Give the " + name);
            }

            return null;
        }

        if (stripped.length() > max) {
            throw new BusinessRuleException("The " + name + " has at most " + max + " characters");
        }

        return stripped;
    }
}
