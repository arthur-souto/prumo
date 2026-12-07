package io.github.arthursouto.prumo.application.port.in.command;

import io.github.arthursouto.prumo.domain.model.story.ChangeSource;
import io.github.arthursouto.prumo.domain.model.story.SubtaskStatus;
import java.util.UUID;

/** {@code source} says who is behind the change: a person on the board (the default) or an agent through MCP. */
public record ChangeSubtaskStatusCommand(UUID userId, UUID workspaceId, String key, SubtaskStatus status, ChangeSource source) {

    public ChangeSubtaskStatusCommand {
        source = source == null ? ChangeSource.USER : source;
    }

    public ChangeSubtaskStatusCommand(UUID userId, UUID workspaceId, String key, SubtaskStatus status) {
        this(userId, workspaceId, key, status, ChangeSource.USER);
    }
}
