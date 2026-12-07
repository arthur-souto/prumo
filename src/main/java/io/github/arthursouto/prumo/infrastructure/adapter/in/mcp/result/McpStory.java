package io.github.arthursouto.prumo.infrastructure.adapter.in.mcp.result;

import io.github.arthursouto.prumo.application.port.in.result.SubtaskView;
import io.github.arthursouto.prumo.domain.model.story.ChecklistItem;
import io.github.arthursouto.prumo.domain.model.story.PullRequest;
import io.github.arthursouto.prumo.domain.model.story.Subtask;
import io.github.arthursouto.prumo.domain.model.story.UserStory;

import java.util.List;
import java.util.UUID;

/** Everything an agent needs to work on a story: what to build, how it is accepted, and the subtasks with branches. */
public record McpStory(String key, String title, String description, String priority, Integer points,
                       List<String> labels, UUID columnId, UUID assigneeId, List<Criterion> acceptanceCriteria,
                       List<McpSubtask> subtasks, List<McpPullRequest> pullRequests) {

    public record Criterion(UUID id, String text, boolean done) {
        public static Criterion from(ChecklistItem item) {
            return new Criterion(item.id(), item.text(), item.done());
        }
    }

    public record McpSubtask(String key, String title, String description, String status, String branch,
                             List<McpPullRequest> pullRequests) {
        public static McpSubtask from(SubtaskView view) {
            Subtask subtask = view.subtask();
            return new McpSubtask(subtask.getKey(), subtask.getTitle(), subtask.getDescription(),
                    subtask.getStatus().name(), subtask.getBranchName(),
                    view.pullRequests().stream().map(McpPullRequest::from).toList());
        }
    }

    public record McpPullRequest(int number, String title, String state, String url) {
        static McpPullRequest from(PullRequest pullRequest) {
            return new McpPullRequest(pullRequest.number(), pullRequest.title(), pullRequest.state().name(),
                    pullRequest.url());
        }
    }

    public static McpStory from(UserStory story, List<SubtaskView> subtasks) {
        return new McpStory(story.getKey(), story.getTitle(), story.getDescription(), story.getPriority().name(),
                story.getStoryPoints(), story.getLabels(), story.getColumnId(), story.getAssigneeId(),
                story.getAcceptanceCriteria().stream().map(Criterion::from).toList(),
                subtasks.stream().map(McpSubtask::from).toList(),
                story.getPullRequests().stream().map(McpPullRequest::from).toList());
    }
}
