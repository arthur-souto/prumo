package io.github.arthursouto.prumo.infrastructure.adapter.in.web.api;

import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.McpOverviewResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Tag(name = "MCP", description = "The MCP server for AI agents, as the settings screen shows it. Needs a browser session.")
@RequestMapping("/api/v1/users/me/mcp")
public interface McpOverviewApi {

    @Operation(summary = "Tools and my agent connections",
            description = "The tools the server offers, and the agents that connected with my tokens, most recent first.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping
    McpOverviewResponse overview(@Parameter(hidden = true) Authentication authentication);
}
