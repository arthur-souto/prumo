package io.github.arthursouto.prumo.application.port.in.command;

import io.github.arthursouto.prumo.domain.model.story.ChangeSource;

import java.util.UUID;

/** {@code source} says who is behind it: a person on the board (the default) or an agent through MCP. */
public record CreateSubtaskCommand(UUID userId, UUID workspaceId, String storyKey, String title, String description,
                                   boolean createBranch, String branchName, ChangeSource source) {

    public CreateSubtaskCommand {
        source = source == null ? ChangeSource.USER : source;
    }

    public CreateSubtaskCommand(UUID userId, UUID workspaceId, String storyKey, String title, String description,
                                boolean createBranch, String branchName) {
        this(userId, workspaceId, storyKey, title, description, createBranch, branchName, ChangeSource.USER);
    }
}
