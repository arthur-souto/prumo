package io.github.arthursouto.prumo.application.port.in.command;

import java.util.UUID;

public record GetEvidenceContentQuery(UUID userId, UUID workspaceId, UUID evidenceId) {
}
