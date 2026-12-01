package io.github.arthursouto.prumo.domain.model.presence;

import java.util.UUID;

/**
 * Who someone online is, as the other members see them: only the id, the name and the photo. Kept with the presence
 * while the person is online, so the name and photo are read once per arrival, not on every heartbeat.
 */
public record PresentMember(UUID userId, String name, String avatarUrl) {
}
