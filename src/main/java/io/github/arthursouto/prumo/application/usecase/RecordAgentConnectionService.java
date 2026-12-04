package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.RecordAgentConnectionUseCase;
import io.github.arthursouto.prumo.application.port.in.command.RecordAgentConnectionCommand;
import io.github.arthursouto.prumo.application.port.out.AgentConnectionRepositoryPort;
import io.github.arthursouto.prumo.domain.model.auth.AgentConnection;
import java.time.Clock;

public class RecordAgentConnectionService implements RecordAgentConnectionUseCase {

    private final AgentConnectionRepositoryPort connections;
    private final Clock clock;

    public RecordAgentConnectionService(AgentConnectionRepositoryPort connections, Clock clock) {
        this.connections = connections;
        this.clock = clock;
    }

    @Override
    public void execute(RecordAgentConnectionCommand command) {
        connections.save(new AgentConnection(command.tokenId(), command.clientName(), command.clientVersion(), clock.instant()));
    }
}
