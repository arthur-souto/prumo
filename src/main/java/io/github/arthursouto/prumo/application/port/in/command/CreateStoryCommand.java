package io.github.arthursouto.prumo.application.port.in.command;

import io.github.arthursouto.prumo.domain.model.story.ChangeSource;
import io.github.arthursouto.prumo.domain.model.story.StoryPriority;
import java.util.List;
import java.util.UUID;

/** {@code source} says who is behind it: a person on the board (the default) or an agent through MCP. */
public record CreateStoryCommand(
        UUID userId,
        UUID workspaceId,
        String title,
        String description,
        StoryPriority priority,
        Integer storyPoints,
        List<String> labels,
        List<ChecklistInput> acceptanceCriteria,
        UUID columnId,
        ChangeSource source
) {

    public CreateStoryCommand {
        source = source == null ? ChangeSource.USER : source;
    }

    public CreateStoryCommand(UUID userId, UUID workspaceId, String title, String description, StoryPriority priority,
                              Integer storyPoints, List<String> labels, List<ChecklistInput> acceptanceCriteria, UUID columnId) {
        this(userId, workspaceId, title, description, priority, storyPoints, labels, acceptanceCriteria, columnId, ChangeSource.USER);
    }
}
