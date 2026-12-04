package io.github.arthursouto.prumo.application.port.in.result;

import java.time.Instant;

public record AgentConnectionResult(String tokenName, boolean tokenActive, String clientName, String clientVersion,
                                    Instant lastConnectedAt) {
}
