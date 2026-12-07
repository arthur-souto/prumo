package io.github.arthursouto.prumo.application.port.in.command;

import io.github.arthursouto.prumo.domain.model.story.ChangeSource;
import io.github.arthursouto.prumo.domain.model.story.StoryPriority;
import java.util.List;
import java.util.UUID;

/** {@code source} says who is behind the edit: a person on the board (the default) or an agent through MCP. */
public record UpdateStoryCommand(
        UUID userId,
        UUID workspaceId,
        String key,
        String title,
        String description,
        StoryPriority priority,
        Integer storyPoints,
        List<String> labels,
        List<ChecklistInput> acceptanceCriteria,
        Long version,
        Base base,
        ChangeSource source
) {

    public UpdateStoryCommand {
        source = source == null ? ChangeSource.USER : source;
    }

    /**
     * The values of the editable fields as the editor last saw them (the story at {@code version}). With it, an edit
     * from an outdated version can be merged with what others changed meanwhile; without it, it is only refused.
     */
    public record Base(
            String title,
            String description,
            StoryPriority priority,
            Integer storyPoints,
            List<String> labels,
            List<ChecklistInput> acceptanceCriteria
    ) {
    }

    public UpdateStoryCommand(UUID userId, UUID workspaceId, String key, String title, String description, StoryPriority priority,
                              Integer storyPoints, List<String> labels, List<ChecklistInput> acceptanceCriteria, Long version, Base base) {
        this(userId, workspaceId, key, title, description, priority, storyPoints, labels, acceptanceCriteria, version, base,
                ChangeSource.USER);
    }

    /** An edit that does not say what it started from: applied only if the story is still at {@code version}. */
    public UpdateStoryCommand(UUID userId, UUID workspaceId, String key, String title, String description, StoryPriority priority,
                              Integer storyPoints, List<String> labels, List<ChecklistInput> acceptanceCriteria, Long version) {
        this(userId, workspaceId, key, title, description, priority, storyPoints, labels, acceptanceCriteria, version, null);
    }
}
