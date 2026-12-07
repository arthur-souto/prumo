package io.github.arthursouto.prumo.application.port.in.command;

import io.github.arthursouto.prumo.domain.model.story.ChangeSource;

import java.util.UUID;

/** {@code source} says who is behind the move: a person on the board (the default) or an agent through MCP. */
public record MoveStoryCommand(
        UUID userId,
        UUID workspaceId,
        String key,
        UUID columnId,
        UUID afterStoryId,
        UUID beforeStoryId,
        ChangeSource source
) {

    public MoveStoryCommand {
        source = source == null ? ChangeSource.USER : source;
    }

    public MoveStoryCommand(UUID userId, UUID workspaceId, String key, UUID columnId, UUID afterStoryId, UUID beforeStoryId) {
        this(userId, workspaceId, key, columnId, afterStoryId, beforeStoryId, ChangeSource.USER);
    }
}
