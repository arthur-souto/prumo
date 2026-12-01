package io.github.arthursouto.prumo.application.port.out.realtime;

import io.github.arthursouto.prumo.domain.model.story.ChangeSource;

import java.util.UUID;

/** Who caused an event: a member ({@code userId}) or the GitHub pull request sync ({@code userId} null). */
public record EventActor(UUID userId, ChangeSource source) {
}
