package io.github.arthursouto.prumo.infrastructure.adapter.in.mcp;

import io.github.arthursouto.prumo.domain.model.auth.TokenScope;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpTransportContextExtractor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.function.ServerRequest;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Who is calling a tool, and with what scope. The MCP server may run a tool off the request thread, where the
 * SecurityContextHolder is empty, so the user id and the token scope are copied into the transport context while still
 * on the request thread, after Spring Security authenticated the bearer token (a JWT or a personal access token).
 * <p>
 * A tool that writes runs its use case inside {@link #call}, which binds the scope to the running thread so that
 * {@code WorkspaceAccess} sees it (see {@link McpCallerScope}). The tool never reads or decides the scope itself.
 */
public final class McpCaller {

    private static final String USER_ID = "prumo.userId";
    private static final String SCOPE = "prumo.scope";

    private static final ScopedValue<TokenScope> BOUND_SCOPE = ScopedValue.newInstance();

    private McpCaller() {
    }

    public static McpTransportContextExtractor<ServerRequest> extractor() {
        return request -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

            if (authentication == null || !authentication.isAuthenticated()) {
                return McpTransportContext.EMPTY;
            }

            return McpTransportContext.create(Map.of(
                    USER_ID, authentication.getName(),
                    SCOPE, scopeOf(authentication).name()));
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

    /** The scope the token carries; a call whose context has none is treated as READ, so it fails closed. */
    public static TokenScope scope(McpTransportContext context) {
        Object scope = context == null ? null : context.get(SCOPE);

        return scope == null ? TokenScope.READ : TokenScope.valueOf(scope.toString());
    }

    /** Runs {@code action} with the caller's scope visible to the authorization guard, on whatever thread this is. */
    public static <T> T call(McpTransportContext context, Supplier<T> action) {
        return ScopedValue.where(BOUND_SCOPE, scope(context)).call(action::get);
    }

    /** The scope bound by {@link #call} to the running thread, if a tool is running. */
    static Optional<TokenScope> boundScope() {
        return BOUND_SCOPE.isBound() ? Optional.of(BOUND_SCOPE.get()) : Optional.empty();
    }

    /** A JWT (a person at the web app) can do what their role allows; only a READ token is held back. */
    private static TokenScope scopeOf(Authentication authentication) {
        boolean read = authentication.getAuthorities().stream()
                .anyMatch(authority -> TokenScope.READ.authority().equals(authority.getAuthority()));

        return read ? TokenScope.READ : TokenScope.WRITE;
    }
}
