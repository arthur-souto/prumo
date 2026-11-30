package io.github.arthursouto.prumo.application.port.in.command;

import java.io.InputStream;
import java.util.UUID;

/**
 * The file's bytes, as sent; its name and the type the client claimed are not used. The use case closes the stream.
 * criterionId, when set, must be one of the story's acceptance criteria.
 */
public record UploadEvidenceCommand(UUID userId, UUID workspaceId, String storyKey, UUID criterionId, InputStream content) {
}
