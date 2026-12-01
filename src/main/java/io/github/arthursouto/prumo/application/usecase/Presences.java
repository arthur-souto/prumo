package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.out.PresenceRegistryPort;
import io.github.arthursouto.prumo.application.port.out.RealtimePublisherPort;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.realtime.PresencePayloads;
import io.github.arthursouto.prumo.domain.model.presence.Presence;
import io.github.arthursouto.prumo.domain.model.presence.PresenceChange;
import io.github.arthursouto.prumo.domain.model.presence.PresentMember;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the presence use cases share: changing who is online in the registry and telling the other members. Every
 * message about a person goes to everyone in the workspace except that person (nobody sees themselves). Authorization
 * is up to the caller.
 */
public class Presences {

    private final PresenceRegistryPort registry;
    private final RealtimePublisherPort publisher;
    private final UserRepositoryPort userRepository;
    private final Clock clock;
    private final Settings settings;

    /**
     * @param timeout            a tab without a heartbeat for this long is gone
     * @param grace              a tab whose stream closed is gone after this long, unless it reconnects
     * @param maxSessionsPerUser tabs kept per person and workspace; past it the oldest is dropped
     * @param maxPeople          people kept online per workspace; past it, newcomers are not shown
     */
    public record Settings(Duration timeout, Duration grace, int maxSessionsPerUser, int maxPeople) {
    }

    private record Outcome(PresenceChange change, Presence presence) {
    }

    public Presences(PresenceRegistryPort registry, RealtimePublisherPort publisher, UserRepositoryPort userRepository,
                     Clock clock, Settings settings) {
        this.registry = registry;
        this.publisher = publisher;
        this.userRepository = userRepository;
        this.clock = clock;
        this.settings = settings;
    }

    /** A heartbeat of an authorized member's tab. The name and photo are read only when the person comes online. */
    public void heartbeat(UUID workspaceId, UUID userId, UUID sessionId, String storyKey) {
        heartbeat(workspaceId, userId, sessionId, storyKey, null);
    }

    /** Same, with the field of the open story the tab is typing in (already checked by the caller), or null. */
    public void heartbeat(UUID workspaceId, UUID userId, UUID sessionId, String storyKey, String editing) {
        Instant now = clock.instant();
        Outcome outcome = registry.update(workspaceId, presence -> outcome(presence.heartbeat(userId, sessionId, storyKey, editing, now,
                settings.maxSessionsPerUser()), presence.of(userId).orElse(null)));

        if (outcome.change() == PresenceChange.UNKNOWN) {
            PresentMember member = userRepository.findById(userId)
                    .map(user -> new PresentMember(user.getId(), user.getName(), user.getAvatarUrl()))
                    .orElse(null);
            if (member == null) {
                return;
            }
            outcome = registry.update(workspaceId, presence -> outcome(presence.join(member, sessionId, storyKey, editing, now,
                    settings.maxSessionsPerUser(), settings.maxPeople()), presence.of(userId).orElse(null)));
        }

        publish(workspaceId, userId, outcome);
    }

    /** Everyone else online, for the snapshot of a stream that just opened; the tab no longer counts as disconnected. */
    public List<Presence> connected(UUID workspaceId, UUID userId, UUID sessionId) {
        return registry.update(workspaceId, presence -> {
            presence.reconnect(userId, sessionId);
            return presence.others(userId);
        });
    }

    /** The tab's last stream closed: it stays online for the grace period, in case it reconnects. */
    public void disconnected(UUID workspaceId, UUID userId, UUID sessionId) {
        Instant now = clock.instant();
        registry.update(workspaceId, presence -> {
            presence.disconnect(userId, sessionId, now);
            return null;
        });
    }

    /** Takes a person offline in the workspace at once and closes their streams: they left or were removed. */
    public void evict(UUID workspaceId, UUID userId) {
        Boolean wasOnline = registry.update(workspaceId, presence -> presence.remove(userId));
        if (Boolean.TRUE.equals(wasOnline)) {
            publisher.broadcastExcept(workspaceId, userId, PresencePayloads.left(userId));
        }
        publisher.close(workspaceId, userId);
    }

    /** Removes the tabs that stopped sending heartbeats or did not reconnect in time, in every workspace. */
    public void expire() {
        Instant now = clock.instant();
        for (UUID workspaceId : registry.workspaces()) {
            Map<UUID, Outcome> changes = registry.update(workspaceId, presence -> {
                Map<UUID, Outcome> outcomes = new LinkedHashMap<>();
                presence.expire(now, settings.timeout(), settings.grace())
                        .forEach((userId, change) -> outcomes.put(userId, outcome(change, presence.of(userId).orElse(null))));
                return outcomes;
            });
            changes.forEach((userId, outcome) -> publish(workspaceId, userId, outcome));
        }
    }

    private static Outcome outcome(PresenceChange change, Presence presence) {
        return new Outcome(change, presence);
    }

    private void publish(UUID workspaceId, UUID userId, Outcome outcome) {
        switch (outcome.change()) {
            case JOINED -> publisher.broadcastExcept(workspaceId, userId, PresencePayloads.joined(outcome.presence()));
            case VIEWING -> publisher.broadcastExcept(workspaceId, userId, PresencePayloads.viewing(outcome.presence()));
            case EDITING -> publisher.broadcastExcept(workspaceId, userId, PresencePayloads.editing(outcome.presence()));
            case VIEWING_AND_EDITING -> {
                publisher.broadcastExcept(workspaceId, userId, PresencePayloads.viewing(outcome.presence()));
                publisher.broadcastExcept(workspaceId, userId, PresencePayloads.editing(outcome.presence()));
            }
            case LEFT -> publisher.broadcastExcept(workspaceId, userId, PresencePayloads.left(userId));
            case NONE, UNKNOWN -> {
            }
        }
    }
}
