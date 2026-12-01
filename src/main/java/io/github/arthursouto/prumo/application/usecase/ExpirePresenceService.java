package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.ExpirePresenceUseCase;

public class ExpirePresenceService implements ExpirePresenceUseCase {

    private final Presences presences;

    public ExpirePresenceService(Presences presences) {
        this.presences = presences;
    }

    @Override
    public void execute() {
        presences.expire();
    }
}
