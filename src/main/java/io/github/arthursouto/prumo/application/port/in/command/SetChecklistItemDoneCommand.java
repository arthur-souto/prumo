package io.github.arthursouto.prumo.application.port.in.command;

import io.github.arthursouto.prumo.domain.model.story.ChangeSource;

import java.util.UUID;

/** {@code source} says who is behind the change: a person on the board (the default) or an agent through MCP. */
public record SetChecklistItemDoneCommand(UUID userId, UUID workspaceId, String key, UUID itemId, boolean done, ChangeSource source) {

    public SetChecklistItemDoneCommand {
        source = source == null ? ChangeSource.USER : source;
    }

    public SetChecklistItemDoneCommand(UUID userId, UUID workspaceId, String key, UUID itemId, boolean done) {
        this(userId, workspaceId, key, itemId, done, ChangeSource.USER);
    }
}
