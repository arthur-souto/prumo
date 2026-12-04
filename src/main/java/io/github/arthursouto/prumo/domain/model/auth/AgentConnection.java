package io.github.arthursouto.prumo.domain.model.auth;

import java.time.Instant;
import java.util.UUID;

/** The last time an AI agent, as it names itself, connected with a personal access token. */
public record AgentConnection(UUID tokenId, String clientName, String clientVersion, Instant lastConnectedAt) {
}
