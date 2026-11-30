package io.github.arthursouto.prumo.application.port.in.command;

import java.util.UUID;

public record ListEvidencesQuery(UUID userId, UUID workspaceId, String storyKey) {
}
