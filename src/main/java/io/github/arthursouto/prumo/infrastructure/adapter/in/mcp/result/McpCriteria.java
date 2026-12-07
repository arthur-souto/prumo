package io.github.arthursouto.prumo.infrastructure.adapter.in.mcp.result;

import io.github.arthursouto.prumo.domain.model.story.UserStory;

import java.util.List;

/** The acceptance criteria of a story after a change, so the agent sees what is still open. */
public record McpCriteria(String storyKey, List<McpStory.Criterion> acceptanceCriteria) {

    public static McpCriteria from(UserStory story) {
        return new McpCriteria(story.getKey(),
                story.getAcceptanceCriteria().stream().map(McpStory.Criterion::from).toList());
    }
}
