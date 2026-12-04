package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.result.AgentConnectionResult;
import java.util.List;
import java.util.UUID;

public interface ListAgentConnectionsUseCase {

    List<AgentConnectionResult> execute(UUID userId);
}
