package io.github.arthursouto.prumo.infrastructure.adapter.in.web.realtime;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * The browser tab a request came from, so the live board can tell that tab its own changes apart: it sends its
 * session id in {@value #HEADER} on every change, the {@link Filter} keeps it on the request, and the event log stamps
 * it as the {@code origin} of the events the request publishes.
 *
 * <p>It is a hint for the browser and nothing else: it is never used as identity or to authorise anything (that is
 * the token's job), a value that is not a UUID is ignored, and work done outside a request (the scheduled pull request
 * sync) has no origin.</p>
 */
public final class RequestOrigin {

    public static final String HEADER = "X-Prumo-Session";

    private static final String ATTRIBUTE = RequestOrigin.class.getName();
    private static final Pattern UUID_TEXT = Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private RequestOrigin() {
    }

    /** The tab of the request being handled on this thread, or null. */
    public static UUID current() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        Object origin = attributes == null ? null : attributes.getAttribute(ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
        return origin instanceof UUID id ? id : null;
    }

    /** The header as a UUID; null when it is absent or anything else. */
    static UUID parse(String header) {
        return header != null && UUID_TEXT.matcher(header).matches() ? UUID.fromString(header) : null;
    }

    /** Keeps a valid {@value #HEADER} on the request. */
    public static class Filter extends OncePerRequestFilter {

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            UUID origin = parse(request.getHeader(HEADER));
            if (origin != null) {
                request.setAttribute(ATTRIBUTE, origin);
            }
            chain.doFilter(request, response);
        }
    }
}
