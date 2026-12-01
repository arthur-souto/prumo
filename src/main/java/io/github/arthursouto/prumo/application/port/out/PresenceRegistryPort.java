package io.github.arthursouto.prumo.application.port.out;

import io.github.arthursouto.prumo.domain.model.presence.WorkspacePresence;

import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * Who is online in each workspace (Cowork presence). The adapter keeps it in memory, on this instance only (see
 * docs/cowork.md), and must be safe under concurrent heartbeats.
 */
public interface PresenceRegistryPort {

    /**
     * Runs {@code change} on the workspace's presence with no other change to that workspace running at the same time,
     * and returns its result. The presence of a workspace nobody is online in starts empty, and is dropped again once
     * empty. {@code change} must be quick and must not call out (no I/O).
     */
    <T> T update(UUID workspaceId, Function<WorkspacePresence, T> change);

    /** The workspaces where someone may be online. */
    Set<UUID> workspaces();

    /**
     * Counts a heartbeat of the tab {@code sessionId} of {@code userId} and says whether it is within the rate limit
     * (per tab and per person). One past it is ignored, so a hostile or buggy client cannot flood the server.
     */
    boolean allowHeartbeat(UUID userId, UUID sessionId);
}
