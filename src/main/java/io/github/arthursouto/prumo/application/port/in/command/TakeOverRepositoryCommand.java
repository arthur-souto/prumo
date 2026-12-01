package io.github.arthursouto.prumo.application.port.in.command;

import java.util.UUID;

public record TakeOverRepositoryCommand(UUID userId, UUID workspaceId, UUID repositoryId) {
}
