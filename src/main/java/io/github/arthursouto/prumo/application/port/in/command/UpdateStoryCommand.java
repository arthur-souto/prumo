package io.github.arthursouto.prumo.application.port.in.command;

import io.github.arthursouto.prumo.domain.model.story.StoryPriority;
import java.util.List;
import java.util.UUID;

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
        Base base
) {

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

    /** An edit that does not say what it started from: applied only if the story is still at {@code version}. */
    public UpdateStoryCommand(UUID userId, UUID workspaceId, String key, String title, String description, StoryPriority priority,
                              Integer storyPoints, List<String> labels, List<ChecklistInput> acceptanceCriteria, Long version) {
        this(userId, workspaceId, key, title, description, priority, storyPoints, labels, acceptanceCriteria, version, null);
    }
}
