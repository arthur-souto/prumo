package io.github.arthursouto.prumo.infrastructure.adapter.in.mcp;

import io.github.arthursouto.prumo.application.port.in.GetStoryUseCase;
import io.github.arthursouto.prumo.application.port.in.ListStoriesUseCase;
import io.github.arthursouto.prumo.application.port.in.ListSubtasksUseCase;
import io.github.arthursouto.prumo.application.port.in.SuggestSubtaskBranchUseCase;
import io.github.arthursouto.prumo.application.port.in.command.GetStoryQuery;
import io.github.arthursouto.prumo.application.port.in.command.ListStoriesQuery;
import io.github.arthursouto.prumo.application.port.in.command.ListSubtasksQuery;
import io.github.arthursouto.prumo.application.port.in.command.SuggestSubtaskBranchQuery;
import io.github.arthursouto.prumo.application.port.out.query.SortDirection;
import io.github.arthursouto.prumo.application.port.out.query.StorySort;
import io.github.arthursouto.prumo.infrastructure.adapter.in.mcp.result.McpStory;
import io.github.arthursouto.prumo.infrastructure.adapter.in.mcp.result.McpStoryPage;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.modelcontextprotocol.common.McpTransportContext;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Read-only tools about stories. Authorization stays in the use cases: each one checks the caller's membership. */
@Component
public class StoryMcpTools {

    private static final int PAGE_SIZE = 20;

    private final ListStoriesUseCase listStories;
    private final GetStoryUseCase getStory;
    private final ListSubtasksUseCase listSubtasks;
    private final SuggestSubtaskBranchUseCase suggestBranch;

    public StoryMcpTools(ListStoriesUseCase listStories, GetStoryUseCase getStory,
                         ListSubtasksUseCase listSubtasks, SuggestSubtaskBranchUseCase suggestBranch) {
        this.listStories = listStories;
        this.getStory = getStory;
        this.listSubtasks = listSubtasks;
        this.suggestBranch = suggestBranch;
    }

    @McpTool(name = "search_stories",
            description = "Searches the stories of a workspace by text in the key, title or description, optionally only "
                    + "in one board column. Returns 20 per page, newest first.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    public McpStoryPage searchStories(McpTransportContext context,
                                      @McpToolParam(description = "Workspace id, from list_workspaces") UUID workspaceId,
                                      @McpToolParam(description = "Text to search for", required = false) String text,
                                      @McpToolParam(description = "Only stories in this column id, from get_board", required = false) UUID columnId,
                                      @McpToolParam(description = "Page number, starting at 0", required = false) Integer page) {
        ListStoriesQuery query = new ListStoriesQuery(
                McpCaller.userId(context), workspaceId, text, null, null,
                columnId == null ? null : List.of(columnId),
                null, null, null, null, StorySort.NUMBER, SortDirection.DESC, page, PAGE_SIZE);

        return McpStoryPage.from(listStories.execute(query));
    }

    @McpTool(name = "get_story",
            description = "Reads one story by its key, such as PRU-12: description, acceptance criteria, subtasks with "
                    + "their status and branch, and linked pull requests. Use it before working on a story.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    public McpStory getStory(McpTransportContext context,
                             @McpToolParam(description = "Workspace id, from list_workspaces") UUID workspaceId,
                             @McpToolParam(description = "Story key, such as PRU-12") String key) {
        UUID userId = McpCaller.userId(context);
        String storyKey = key.trim().toUpperCase(Locale.ROOT);
        UserStory story = getStory.execute(new GetStoryQuery(userId, workspaceId, storyKey));

        return McpStory.from(story, listSubtasks.execute(new ListSubtasksQuery(userId, workspaceId, storyKey)));
    }

    @McpTool(name = "suggest_branch",
            description = "Suggests the git branch for a subtask, such as feature/PRU-13-login-with-github. Prumo links "
                    + "pull requests to the subtask by the key in this branch name, so use it as given.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    public String suggestBranch(McpTransportContext context,
                                @McpToolParam(description = "Workspace id, from list_workspaces") UUID workspaceId,
                                @McpToolParam(description = "Subtask key, such as PRU-13") String key) {
        return suggestBranch.execute(new SuggestSubtaskBranchQuery(
                McpCaller.userId(context), workspaceId, key.trim().toUpperCase(Locale.ROOT)));
    }
}