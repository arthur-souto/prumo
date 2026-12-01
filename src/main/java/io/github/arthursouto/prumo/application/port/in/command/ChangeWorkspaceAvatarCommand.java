package io.github.arthursouto.prumo.application.port.in.command;

import java.io.InputStream;
import java.util.UUID;

/** The picture's bytes, as sent; its name and the type the client claimed are not used. The use case closes the stream. */
public record ChangeWorkspaceAvatarCommand(UUID userId, UUID workspaceId, InputStream content) {
}
