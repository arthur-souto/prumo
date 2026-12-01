package io.github.arthursouto.prumo.infrastructure.adapter.in.web.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

@Tag(name = "Realtime", description = "Cowork: the workspace's real-time channel (server-sent events)")
@RequestMapping("/api/v1/workspaces/{workspaceId}/realtime")
public interface RealtimeApi {

    @Operation(summary = "Connect to the workspace's real-time channel",
            description = "A text/event-stream of JSON messages {\"type\": \"...\", \"payload\": {...}}. The first one is always "
                    + "a presence.snapshot, then a workspace.sync with the live board's position; with epoch and since, the board "
                    + "events missed since then follow it (or workspace.sync says resync when they cannot). Any member may connect; someone "
                    + "outside the workspace gets 404. The stream closes when the token used to connect expires, and right "
                    + "away when the member leaves or is removed; the client reconnects with a fresh token. Comments are sent "
                    + "periodically to keep the connection open.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter connect(
            @Parameter(hidden = true) Authentication authentication,
            @PathVariable UUID workspaceId,
            @Parameter(description = "Identifies the browser tab; a new connection from the same tab replaces the previous one")
            @RequestParam UUID sessionId,
            @Parameter(description = "Epoch of the tab's board (the sync of the board response, or of a later workspace.sync); sent with since")
            @RequestParam(required = false) String epoch,
            @Parameter(description = "Last live board version the tab applied; the events after it are replayed when possible")
            @RequestParam(required = false) String since
    );
}
