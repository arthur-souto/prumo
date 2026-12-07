package io.github.arthursouto.prumo.application.port.in.command;

import io.github.arthursouto.prumo.domain.model.story.ChangeSource;

import java.util.UUID;

/**
 * A comment on a story or, when subtaskKey is set, on that subtask. {@code source} says who is behind it: a person
 * (the default) or an agent through MCP; it goes out with the live event.
 */
public record AddCommentCommand(UUID userId, UUID workspaceId, String storyKey, String subtaskKey, String body, ChangeSource source) {

    public AddCommentCommand {
        source = source == null ? ChangeSource.USER : source;
    }

    public AddCommentCommand(UUID userId, UUID workspaceId, String storyKey, String subtaskKey, String body) {
        this(userId, workspaceId, storyKey, subtaskKey, body, ChangeSource.USER);
    }
}
