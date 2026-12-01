package io.github.arthursouto.prumo.infrastructure.adapter.in.web.api;

import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.PresenceHeartbeatRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.UUID;

@Tag(name = "Presence", description = "Cowork: who is online in the workspace and which story each person has open")
@RequestMapping("/api/v1/workspaces/{workspaceId}/presence")
public interface PresenceApi {

    @Operation(summary = "Say this tab is still open",
            description = "Sent by each open tab every 10 seconds and when the open story changes. Any member may send it; "
                    + "someone outside the workspace gets 404. The person is the caller; the tab is sessionId (a UUID) and "
                    + "storyKey is the story open in it (like PRU-12) or null. The other members get presence.joined or "
                    + "presence.viewing on the real-time channel. editing (title or description) says which field of that story the "
                    + "person is typing in; it is shown to the others as presence.editing, and only for members who may edit stories. Heartbeats past the rate limit are ignored.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/heartbeat")
    ResponseEntity<Void> heartbeat(
            @Parameter(hidden = true) Authentication authentication,
            @PathVariable UUID workspaceId,
            @Valid @RequestBody PresenceHeartbeatRequest request
    );
}
