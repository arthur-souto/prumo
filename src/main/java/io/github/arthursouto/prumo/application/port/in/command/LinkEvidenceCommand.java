package io.github.arthursouto.prumo.application.port.in.command;

import java.util.UUID;

/** Ties the evidence to an acceptance criterion of its story, or unties it when criterionId is null. */
public record LinkEvidenceCommand(UUID userId, UUID workspaceId, UUID evidenceId, UUID criterionId) {
}
