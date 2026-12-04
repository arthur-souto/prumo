package io.github.arthursouto.prumo.infrastructure.adapter.in.web.security.filter;

import io.github.arthursouto.prumo.application.port.in.RecordAgentConnectionUseCase;
import io.github.arthursouto.prumo.application.port.in.command.RecordAgentConnectionCommand;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.security.auth.PersonalAccessTokenAuthentication;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.SequenceInputStream;
import java.nio.charset.StandardCharsets;

/**
 * Notes which AI agent connected to the MCP server. The server keeps no sessions, so the only moment a client names
 * itself is its {@code initialize} request: when one made with a personal access token succeeds, its
 * {@code clientInfo} is recorded. The name is the client's own claim, for display only. Recording never fails the request.
 */
public class AgentConnectionFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AgentConnectionFilter.class);

    /** An {@code initialize} request is a few hundred bytes; longer bodies are passed on unread. */
    private static final int INSPECTED_BYTES = 16 * 1024;

    private final RecordAgentConnectionUseCase record;
    private final JsonMapper json;
    private final String endpoint;

    public AgentConnectionFilter(RecordAgentConnectionUseCase record, JsonMapper json, String endpoint) {
        this.record = record;
        this.json = json;
        this.endpoint = endpoint;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equals(request.getMethod())
                || !endpoint.equals(request.getRequestURI().substring(request.getContextPath().length()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof PersonalAccessTokenAuthentication token)) {
            chain.doFilter(request, response);
            return;
        }

        InputStream body = request.getInputStream();
        byte[] start = body.readNBytes(INSPECTED_BYTES + 1);
        chain.doFilter(new ReplayedRequest(request, new SequenceInputStream(new ByteArrayInputStream(start), body)), response);

        if (start.length <= INSPECTED_BYTES && response.getStatus() < 300) {
            recordIfInitialize(token, start);
        }
    }

    private void recordIfInitialize(PersonalAccessTokenAuthentication token, byte[] body) {
        try {
            JsonNode message = json.readTree(body);
            if (!"initialize".equals(message.path("method").asString(""))) {
                return;
            }
            JsonNode client = message.path("params").path("clientInfo");
            String name = cut(client.path("name").asString(""), 100);
            if (name.isBlank()) {
                return;
            }
            String version = cut(client.path("version").asString(""), 50);
            record.execute(new RecordAgentConnectionCommand(token.tokenId(), name, version.isBlank() ? null : version));
        } catch (JacksonException notJson) {
            // the MCP server already answered for a body it could not read
        } catch (RuntimeException exception) {
            log.warn("Could not record an agent connection", exception);
        }
    }

    private static String cut(String value, int length) {
        String clean = value.replaceAll("\\p{Cntrl}", "").strip();
        return clean.length() <= length ? clean : clean.substring(0, length);
    }

    /** The same request, with the body readable again from its first byte. */
    private static final class ReplayedRequest extends HttpServletRequestWrapper {

        private final ServletInputStream body;

        private ReplayedRequest(HttpServletRequest request, InputStream replay) {
            super(request);
            this.body = new ServletInputStream() {
                private boolean finished;

                @Override
                public int read() throws IOException {
                    int next = replay.read();
                    finished = next < 0;
                    return next;
                }

                @Override
                public int read(byte[] target, int offset, int length) throws IOException {
                    int count = replay.read(target, offset, length);
                    finished = count < 0;
                    return count;
                }

                @Override
                public boolean isFinished() {
                    return finished;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener listener) {
                    throw new UnsupportedOperationException("The MCP endpoint reads its requests blocking");
                }
            };
        }

        @Override
        public ServletInputStream getInputStream() {
            return body;
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8));
        }
    }
}
