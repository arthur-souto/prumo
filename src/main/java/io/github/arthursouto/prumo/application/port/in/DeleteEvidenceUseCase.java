package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.DeleteEvidenceCommand;

public interface DeleteEvidenceUseCase {

    void execute(DeleteEvidenceCommand command);
}
