package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.RecordAgentConnectionCommand;

public interface RecordAgentConnectionUseCase {

    void execute(RecordAgentConnectionCommand command);
}
