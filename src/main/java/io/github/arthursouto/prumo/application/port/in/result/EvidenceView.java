package io.github.arthursouto.prumo.application.port.in.result;

import io.github.arthursouto.prumo.domain.model.evidence.Evidence;

/** An evidence with its author's profile resolved; the name is null when the account no longer exists. */
public record EvidenceView(Evidence evidence, String authorName, String authorAvatarUrl) {
}
