package io.github.arthursouto.prumo.infrastructure.adapter.in.mcp;

import io.github.arthursouto.prumo.domain.model.auth.TokenScope;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.security.SecurityContextCallerScope;
import io.modelcontextprotocol.common.McpTransportContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.function.ServerRequest;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class McpCallerScopeTest {

    private final McpCallerScope callerScope = new McpCallerScope(new SecurityContextCallerScope());

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aReadTokenCarriesTheReadScopeIntoTheContext() {
        assertThat(McpCaller.scope(extract("SCOPE_READ"))).isEqualTo(TokenScope.READ);
    }

    @Test
    void aWriteTokenCarriesTheWriteScopeIntoTheContext() {
        assertThat(McpCaller.scope(extract("SCOPE_WRITE"))).isEqualTo(TokenScope.WRITE);
    }

    @Test
    void aLoginSessionWithoutAnyScopeIsWritable() {
        assertThat(McpCaller.scope(extract("ROLE_USER"))).isEqualTo(TokenScope.WRITE);
    }

    @Test
    void aContextWithoutScopeFailsClosedAsRead() {
        assertThat(McpCaller.scope(McpTransportContext.EMPTY)).isEqualTo(TokenScope.READ);
    }

    @Test
    void theBoundScopeIsSeenOnAThreadWithoutTheSecurityContext() throws Exception {
        McpTransportContext readContext = extract("SCOPE_READ");
        McpTransportContext writeContext = extract("SCOPE_WRITE");
        SecurityContextHolder.clearContext();

        try (ExecutorService otherThread = Executors.newSingleThreadExecutor()) {
            boolean readOnly = CompletableFuture.supplyAsync(
                    () -> McpCaller.call(readContext, callerScope::readOnly), otherThread).get();
            boolean writable = CompletableFuture.supplyAsync(
                    () -> McpCaller.call(writeContext, callerScope::readOnly), otherThread).get();

            assertThat(readOnly).isTrue();
            assertThat(writable).isFalse();
        }
    }

    @Test
    void aToolCallWithoutScopeInItsContextIsReadOnly() {
        assertThat(McpCaller.call(McpTransportContext.EMPTY, callerScope::readOnly)).isTrue();
    }

    @Test
    void theBindingEndsWhenTheToolReturns() {
        McpCaller.call(extract("SCOPE_READ"), callerScope::readOnly);
        SecurityContextHolder.clearContext();

        assertThat(McpCaller.boundScope()).isEmpty();
        assertThat(callerScope.readOnly()).isFalse();
    }

    @Test
    void outsideAToolTheSpringSecurityContextDecides() {
        SecurityContextHolder.getContext().setAuthentication(authentication("SCOPE_READ"));

        assertThat(callerScope.readOnly()).isTrue();
    }

    private McpTransportContext extract(String authority) {
        SecurityContextHolder.getContext().setAuthentication(authentication(authority));

        return McpCaller.extractor().extract(mock(ServerRequest.class));
    }

    private TestingAuthenticationToken authentication(String authority) {
        return new TestingAuthenticationToken(UUID.randomUUID().toString(), "n/a", authority);
    }
}
