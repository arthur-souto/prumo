package io.github.arthursouto.prumo.infrastructure.adapter.in.mcp.result;

import io.github.arthursouto.prumo.domain.model.story.UserStory;

import java.util.List;
import java.util.UUID;

public record McpStorySummary(
        String key,
        String title,
        String priority,
        Integer points,
        UUID columnId,
        UUID assigneeId,
        List<String> labels
) {

    public static McpStorySummary from(UserStory story) {
        return new McpStorySummary(story.getKey(), story.getTitle(), story.getPriority().name(), story.getStoryPoints(),
                story.getColumnId(), story.getAssigneeId(), story.getLabels());
    }
}