package io.github.arthursouto.prumo.infrastructure.adapter.in.mcp;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpTransportContextExtractor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.function.ServerRequest;

import java.util.Map;
import java.util.UUID;

/**
 * Who is calling a tool. The MCP server may run a tool off the request thread, where the SecurityContextHolder is
 * empty, so the user id is copied into the transport context while still on the request thread, after Spring Security
 * authenticated the bearer token (a JWT or a personal access token).
 */
public final class McpCaller {

    private static final String USER_ID = "prumo.userId";

    private McpCaller() {
    }

    public static McpTransportContextExtractor<ServerRequest> extractor() {
        return request -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

            if (authentication == null || !authentication.isAuthenticated()) {
                return McpTransportContext.EMPTY;
            }

            return McpTransportContext.create(Map.of(USER_ID, authentication.getName()));
        };
    }

    public static UUID userId(McpTransportContext context) {
        Object userId = context == null ? null : context.get(USER_ID);

        if (userId == null) {
            // the security chain answers 401 before a tool runs; reaching here means the chain was bypassed
            throw new IllegalStateException("MCP call without an authenticated user");
        }

        return UUID.fromString(userId.toString());
    }
}