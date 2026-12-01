package io.github.arthursouto.prumo.application.port.out.result;

import java.time.Instant;
import java.util.UUID;

/** A picture uploaded for a person or a workspace, already checked and re-encoded. */
public record StoredAvatar(UUID id, byte[] content, String contentType, Instant createdAt) {
}
