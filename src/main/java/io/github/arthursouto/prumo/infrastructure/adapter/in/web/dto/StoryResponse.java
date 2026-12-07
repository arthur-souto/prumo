package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.github.arthursouto.prumo.domain.model.story.ChangeSource;
import io.github.arthursouto.prumo.domain.model.story.ChecklistItem;
import io.github.arthursouto.prumo.domain.model.story.PullRequest;
import io.github.arthursouto.prumo.domain.model.story.PullRequestState;
import io.github.arthursouto.prumo.domain.model.story.StoryPriority;
import io.github.arthursouto.prumo.domain.model.story.SubtaskProgress;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "A user story")
public record StoryResponse(
        UUID id,
        String key,
        String title,
        String description,
        StoryPriority priority,
        Integer storyPoints,
        UUID columnId,
        @Schema(description = "Who last moved the story: USER on the board, GITHUB for the pull request sync, or AGENT for an AI agent through MCP") ChangeSource columnSource,
        List<String> labels,
        List<ChecklistResponse> acceptanceCriteria,
        UUID repositoryId,
        UUID assigneeId,
        @Schema(description = "Null when the story is in the backlog") UUID sprintId,
        List<PullRequestResponse> pullRequests,
        @Schema(description = "Present on the board; null when not computed for this response") SubtaskProgressResponse subtasks,
        Instant createdAt,
        Instant updatedAt,
        @Schema(description = "Changes with every write to the story; send it back when editing, so a change by someone else is detected") Long version
) {

    public static StoryResponse from(UserStory story) {
        return from(story, null);
    }

    public static StoryResponse from(UserStory story, SubtaskProgress progress) {
        return new StoryResponse(
                story.getId(),
                story.getKey(),
                story.getTitle(),
                story.getDescription(),
                story.getPriority(),
                story.getStoryPoints(),
                story.getColumnId(),
                story.getColumnSource(),
                story.getLabels(),
                story.getAcceptanceCriteria().stream().map(ChecklistResponse::from).toList(),
                story.getRepositoryId(),
                story.getAssigneeId(),
                story.getSprintId(),
                story.getPullRequests().stream().map(PullRequestResponse::from).toList(),
                progress == null ? null : new SubtaskProgressResponse(progress.total(), progress.done()),
                story.getCreatedAt(),
                story.getUpdatedAt(),
                story.getVersion()
        );
    }

    public record SubtaskProgressResponse(int total, int done) {
    }

    public record ChecklistResponse(UUID id, String text, boolean done) {

        static ChecklistResponse from(ChecklistItem item) {
            return new ChecklistResponse(item.id(), item.text(), item.done());
        }
    }

    public record PullRequestResponse(
            int number,
            String title,
            PullRequestState state,
            String url,
            String branch,
            UUID repositoryId,
            UUID subtaskId
    ) {

        static PullRequestResponse from(PullRequest pullRequest) {
            return new PullRequestResponse(
                    pullRequest.number(),
                    pullRequest.title(),
                    pullRequest.state(),
                    pullRequest.url(),
                    pullRequest.branch(),
                    pullRequest.repositoryId(),
                    pullRequest.subtaskId()
            );
        }
    }
}
