package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.domain.model.story.ChangeSource;

import java.util.UUID;

/**
 * Who is behind a change: a person (with their id), an AI agent acting for a person (with the id of the token's
 * owner), or the GitHub pull request sync (no user).
 */
public record Actor(ChangeSource source, UUID userId) {

    public static final Actor GITHUB = new Actor(ChangeSource.GITHUB, null);

    public static Actor user(UUID userId) {
        return new Actor(ChangeSource.USER, userId);
    }

    public static Actor agent(UUID userId) {
        return new Actor(ChangeSource.AGENT, userId);
    }

    /** For a use case whose command says where the change came from. */
    public static Actor of(ChangeSource source, UUID userId) {
        return new Actor(source, userId);
    }
}
