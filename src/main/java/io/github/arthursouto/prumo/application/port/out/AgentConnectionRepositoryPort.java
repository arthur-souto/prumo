package io.github.arthursouto.prumo.application.port.out;

import io.github.arthursouto.prumo.domain.model.auth.AgentConnection;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface AgentConnectionRepositoryPort {

    /** Adds the connection, or moves the one of the same token and client forward. */
    void save(AgentConnection connection);

    /** Most recent first. */
    List<AgentConnection> findAllByTokenIds(Collection<UUID> tokenIds);
}
