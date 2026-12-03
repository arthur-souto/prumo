package io.github.arthursouto.prumo.application.port.in.result;

import io.github.arthursouto.prumo.domain.model.evidence.Evidence;

/**
 * An evidence with its author's profile resolved; the name is null when the account no longer exists.
 * {@code removable} tells whether the user who asked can remove it: its author or an owner or admin of the workspace.
 */
public record EvidenceView(Evidence evidence, String authorName, String authorAvatarUrl, boolean removable, String subtaskKey) {
}
