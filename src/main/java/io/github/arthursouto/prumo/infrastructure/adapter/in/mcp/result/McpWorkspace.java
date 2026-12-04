package io.github.arthursouto.prumo.infrastructure.adapter.in.mcp.result;

import io.github.arthursouto.prumo.domain.model.workspace.Workspace;

import java.util.UUID;

public record McpWorkspace(
        UUID id,
        String name,
        String slug,
        String description
) {

    public static McpWorkspace from(Workspace workspace) {
        return new McpWorkspace(workspace.getId(), workspace.getName(), workspace.getSlug(), workspace.getDescription());
    }
}