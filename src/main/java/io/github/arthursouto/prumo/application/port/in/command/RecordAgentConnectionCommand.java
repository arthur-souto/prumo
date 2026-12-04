package io.github.arthursouto.prumo.application.port.in.command;

import java.util.UUID;

public record RecordAgentConnectionCommand(UUID tokenId, String clientName, String clientVersion) {
}
