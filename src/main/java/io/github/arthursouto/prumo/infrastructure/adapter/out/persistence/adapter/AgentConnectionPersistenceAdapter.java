package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.adapter;

import io.github.arthursouto.prumo.application.port.out.AgentConnectionRepositoryPort;
import io.github.arthursouto.prumo.domain.model.auth.AgentConnection;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity.AgentConnectionEntity;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa.AgentConnectionJpaRepository;
import org.springframework.stereotype.Component;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Component
public class AgentConnectionPersistenceAdapter implements AgentConnectionRepositoryPort {

    private final AgentConnectionJpaRepository repository;

    public AgentConnectionPersistenceAdapter(AgentConnectionJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public void save(AgentConnection connection) {
        repository.save(new AgentConnectionEntity(
                new AgentConnectionEntity.Key(connection.tokenId(), connection.clientName()),
                connection.clientVersion(), connection.lastConnectedAt()));
    }

    @Override
    public List<AgentConnection> findAllByTokenIds(Collection<UUID> tokenIds) {
        return repository.findAllByTokenIds(tokenIds).stream()
                .map(entity -> new AgentConnection(entity.getKey().tokenId(), entity.getKey().clientName(),
                        entity.getClientVersion(), entity.getLastConnectedAt()))
                .toList();
    }
}
