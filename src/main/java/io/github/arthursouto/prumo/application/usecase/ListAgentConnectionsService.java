package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.ListAgentConnectionsUseCase;
import io.github.arthursouto.prumo.application.port.in.result.AgentConnectionResult;
import io.github.arthursouto.prumo.application.port.out.AgentConnectionRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.PersonalAccessTokenRepositoryPort;
import io.github.arthursouto.prumo.domain.model.auth.PersonalAccessToken;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

public class ListAgentConnectionsService implements ListAgentConnectionsUseCase {

    private final PersonalAccessTokenRepositoryPort tokens;
    private final AgentConnectionRepositoryPort connections;
    private final Clock clock;

    public ListAgentConnectionsService(PersonalAccessTokenRepositoryPort tokens,
                                       AgentConnectionRepositoryPort connections,
                                       Clock clock) {
        this.tokens = tokens;
        this.connections = connections;
        this.clock = clock;
    }

    @Override
    public List<AgentConnectionResult> execute(UUID userId) {
        Map<UUID, PersonalAccessToken> mine = tokens.findAllByUserId(userId).stream()
                .collect(Collectors.toMap(PersonalAccessToken::getId, Function.identity()));
        Instant now = clock.instant();

        return connections.findAllByTokenIds(mine.keySet()).stream()
                .map(connection -> {
                    PersonalAccessToken token = mine.get(connection.tokenId());
                    return new AgentConnectionResult(token.getName(), token.isActive(now), connection.clientName(),
                            connection.clientVersion(), connection.lastConnectedAt());
                })
                .toList();
    }
}
