package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import io.github.arthursouto.prumo.application.port.in.ListAgentConnectionsUseCase;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.api.McpOverviewApi;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.McpOverviewResponse;
import io.modelcontextprotocol.server.McpStatelessSyncServer;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RestController;
import java.util.Comparator;
import java.util.UUID;

@RestController
public class McpOverviewController implements McpOverviewApi {

    private final McpStatelessSyncServer server;
    private final ListAgentConnectionsUseCase listConnections;

    public McpOverviewController(McpStatelessSyncServer server, ListAgentConnectionsUseCase listConnections) {
        this.server = server;
        this.listConnections = listConnections;
    }

    @Override
    public McpOverviewResponse overview(Authentication authentication) {
        return McpOverviewResponse.from(
                server.listTools().stream().sorted(Comparator.comparing(Tool::name)).toList(),
                listConnections.execute(UUID.fromString(authentication.getName())));
    }
}
