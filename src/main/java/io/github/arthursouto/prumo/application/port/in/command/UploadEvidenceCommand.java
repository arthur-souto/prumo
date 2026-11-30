package io.github.arthursouto.prumo.application.port.in.command;

import java.io.InputStream;
import java.util.UUID;

/** The file's bytes, as sent. Its name and the type the client claimed are not used. The use case closes the stream. */
public record UploadEvidenceCommand(UUID userId, UUID workspaceId, String storyKey, InputStream content) {
}
