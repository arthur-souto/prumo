package io.github.arthursouto.prumo.application.port.in.command;

import io.github.arthursouto.prumo.domain.model.story.ChangeSource;

import java.util.UUID;

/** Changes only the title of a story. {@code source} says who is behind it: a person (the default) or an agent. */
public record RenameStoryCommand(UUID userId, UUID workspaceId, String key, String title, ChangeSource source) {

    public RenameStoryCommand {
        source = source == null ? ChangeSource.USER : source;
    }
}
