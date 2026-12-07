package io.github.arthursouto.prumo.infrastructure.adapter.in.mcp;

import io.github.arthursouto.prumo.application.port.out.CallerScopePort;
import io.github.arthursouto.prumo.domain.model.auth.TokenScope;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.security.SecurityContextCallerScope;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * The {@link CallerScopePort} the use cases see. Inside an MCP tool it answers with the scope bound by
 * {@link McpCaller#call}, which came from the request's token; everywhere else it falls back to the Spring Security
 * context, as the REST controllers need.
 */
@Primary
@Component
public class McpCallerScope implements CallerScopePort {

    private final SecurityContextCallerScope securityContext;

    public McpCallerScope(SecurityContextCallerScope securityContext) {
        this.securityContext = securityContext;
    }

    @Override
    public boolean readOnly() {
        return McpCaller.boundScope()
                .map(scope -> scope == TokenScope.READ)
                .orElseGet(securityContext::readOnly);
    }
}
