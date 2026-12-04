package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.github.arthursouto.prumo.application.port.in.result.AgentConnectionResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public record McpOverviewResponse(List<McpToolResponse> tools, List<Connection> connections) {

    public record McpToolResponse(String name, String description, boolean readOnly, List<Parameter> parameters) {

        static McpToolResponse from(Tool tool) {
            Map<?, ?> properties = tool.inputSchema().get("properties") instanceof Map<?, ?> found ? found : Map.of();
            List<?> required = tool.inputSchema().get("required") instanceof List<?> found ? found : List.of();

            return new McpToolResponse(tool.name(), tool.description(),
                    tool.annotations() != null && Boolean.TRUE.equals(tool.annotations().readOnlyHint()),
                    properties.keySet().stream()
                            .map(String::valueOf)
                            .map(name -> new Parameter(name, required.contains(name)))
                            .toList());
        }
    }

    public record Parameter(String name, boolean required) {
    }

    public record Connection(String clientName, String clientVersion, String tokenName, boolean tokenActive,
                             Instant lastConnectedAt) {

        static Connection from(AgentConnectionResult result) {
            return new Connection(result.clientName(), result.clientVersion(), result.tokenName(), result.tokenActive(),
                    result.lastConnectedAt());
        }
    }

    public static McpOverviewResponse from(List<Tool> tools, List<AgentConnectionResult> connections) {
        return new McpOverviewResponse(tools.stream().map(McpToolResponse::from).toList(),
                connections.stream().map(Connection::from).toList());
    }
}
