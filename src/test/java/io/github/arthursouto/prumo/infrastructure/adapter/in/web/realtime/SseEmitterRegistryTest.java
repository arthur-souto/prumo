package io.github.arthursouto.prumo.infrastructure.adapter.in.web.realtime;

import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeMessage;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeStream;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SseEmitterRegistryTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneOffset.UTC);
    private final Instant expiry = clock.instant().plusSeconds(900);
    private final UUID workspace = UUID.randomUUID();

    private SseEmitterRegistry registry(int perUser, int perWorkspace) {
        return new SseEmitterRegistry(JsonMapper.builder().build(), clock, perUser, perWorkspace, (workspaceId, userId, sessionId) -> {
        });
    }

    @Test
    void theSameTabReplacesItsStream() {
        SseEmitterRegistry registry = registry(10, 10);
        UUID user = UUID.randomUUID();
        UUID tab = UUID.randomUUID();

        registry.open(workspace, user, tab, expiry);
        registry.open(workspace, user, tab, expiry);
        registry.open(workspace, user, UUID.randomUUID(), expiry);

        assertThat(registry.size()).isEqualTo(2);
    }

    @Test
    void anotherUsersTabWithTheSameSessionIdIsNotReplaced() {
        SseEmitterRegistry registry = registry(10, 10);
        UUID tab = UUID.randomUUID();

        registry.open(workspace, UUID.randomUUID(), tab, expiry);
        registry.open(workspace, UUID.randomUUID(), tab, expiry);

        assertThat(registry.size()).isEqualTo(2);
    }

    @Test
    void pastTheLimitPerUserTheOldestStreamCloses() {
        SseEmitterRegistry registry = registry(2, 10);
        UUID user = UUID.randomUUID();

        RealtimeStream oldest = registry.open(workspace, user, UUID.randomUUID(), expiry);
        registry.open(UUID.randomUUID(), user, UUID.randomUUID(), expiry);
        RealtimeStream newest = registry.open(workspace, user, UUID.randomUUID(), expiry);

        assertThat(registry.size()).isEqualTo(2);
        assertThat(isOpen(registry, oldest)).isFalse();
        assertThat(isOpen(registry, newest)).isTrue();
    }

    @Test
    void pastTheLimitPerWorkspaceTheOldestStreamCloses() {
        SseEmitterRegistry registry = registry(10, 2);

        RealtimeStream oldest = registry.open(workspace, UUID.randomUUID(), UUID.randomUUID(), expiry);
        registry.open(workspace, UUID.randomUUID(), UUID.randomUUID(), expiry);
        registry.open(workspace, UUID.randomUUID(), UUID.randomUUID(), expiry);
        registry.open(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), expiry);

        assertThat(registry.size()).isEqualTo(3);
        assertThat(isOpen(registry, oldest)).isFalse();
    }

    @Test
    void closingAUserOnlyClosesTheirStreamsInThatWorkspace() {
        SseEmitterRegistry registry = registry(10, 10);
        UUID user = UUID.randomUUID();
        UUID elsewhere = UUID.randomUUID();
        registry.open(workspace, user, UUID.randomUUID(), expiry);
        registry.open(workspace, user, UUID.randomUUID(), expiry);
        RealtimeStream other = registry.open(workspace, UUID.randomUUID(), UUID.randomUUID(), expiry);
        RealtimeStream sameUserElsewhere = registry.open(elsewhere, user, UUID.randomUUID(), expiry);

        registry.close(workspace, user);

        assertThat(registry.size()).isEqualTo(2);
        assertThat(isOpen(registry, other)).isTrue();
        assertThat(isOpen(registry, sameUserElsewhere)).isTrue();
    }

    @Test
    void publishingToAnEmptyRoomOrBeforeTheResponseStartsDoesNotFail() {
        SseEmitterRegistry registry = registry(10, 10);
        RealtimeStream stream = registry.open(workspace, UUID.randomUUID(), UUID.randomUUID(), expiry);
        RealtimeMessage message = new RealtimeMessage(RealtimeMessage.PRESENCE_SNAPSHOT, Map.of("members", List.of()));

        registry.send(stream, message);
        registry.broadcast(workspace, message);
        registry.broadcast(UUID.randomUUID(), message);
        registry.keepAlive();

        assertThat(isOpen(registry, stream)).isTrue();
    }

    @Test
    void aSlowStreamDoesNotHoldUpThePublisherAndIsClosedWhenItsQueueOverflows() {
        List<Runnable> pending = new java.util.ArrayList<>();
        SseEmitterRegistry registry = new SseEmitterRegistry(JsonMapper.builder().build(), clock, 10, 10,
                (workspaceId, userId, sessionId) -> {
                }, pending::add, 3);
        RealtimeStream slow = registry.open(workspace, UUID.randomUUID(), UUID.randomUUID(), expiry);
        RealtimeMessage message = new RealtimeMessage(RealtimeMessage.PRESENCE_LEFT, Map.of("userId", "x"));

        // nothing is written yet: the publisher only queues, and one writing task is scheduled per stream
        registry.broadcast(workspace, message);
        registry.broadcast(workspace, message);
        registry.deliverSerialized(workspace, "{}");
        assertThat(pending).hasSize(1);
        assertThat(isOpen(registry, slow)).isTrue();

        registry.broadcast(workspace, message);

        assertThat(isOpen(registry, slow)).isFalse();
        RealtimeStream fresh = registry.open(workspace, UUID.randomUUID(), UUID.randomUUID(), expiry);
        registry.broadcast(workspace, message);
        assertThat(isOpen(registry, fresh)).isTrue();
        pending.forEach(Runnable::run);
        assertThat(isOpen(registry, fresh)).isTrue();
    }

    @Test
    void aReplacedStreamHandsTheControllerAClosedEmitter() {
        SseEmitterRegistry registry = registry(10, 10);

        assertThat(registry.emitter(new RealtimeStream(UUID.randomUUID()))).isNotNull();
    }

    private static boolean isOpen(SseEmitterRegistry registry, RealtimeStream stream) {
        return registry.isOpen(stream);
    }
}
