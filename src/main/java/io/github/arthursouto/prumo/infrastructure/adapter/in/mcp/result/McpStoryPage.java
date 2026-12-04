package io.github.arthursouto.prumo.infrastructure.adapter.in.mcp.result;

import io.github.arthursouto.prumo.application.port.out.result.PageResult;
import io.github.arthursouto.prumo.domain.model.story.UserStory;

import java.util.List;

public record McpStoryPage(List<McpStorySummary> stories, int page, int totalPages, long totalStories) {

    public static McpStoryPage from(PageResult<UserStory> result) {
        return new McpStoryPage(result.items().stream().map(McpStorySummary::from).toList(), result.page(),
                result.totalPages(), result.totalItems());
    }
}
