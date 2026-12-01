package io.github.arthursouto.prumo.infrastructure.adapter.out.presence;

import io.github.arthursouto.prumo.domain.model.presence.Presence;
import io.github.arthursouto.prumo.domain.model.presence.PresenceChange;
import io.github.arthursouto.prumo.domain.model.presence.PresentMember;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryPresenceRegistryTest {

    private static final Duration WINDOW = Duration.ofSeconds(10);

    private final MovingClock clock = new MovingClock(Instant.parse("2026-12-01T12:00:00Z"));

    @Test
    void manyHeartbeatsAtOnceInOneWorkspaceKeepEveryoneAndJoinEachPersonOnce() throws Exception {
        InMemoryPresenceRegistry registry = new InMemoryPresenceRegistry(clock, WINDOW, 1_000, 1_000);
        UUID workspaceId = UUID.randomUUID();
        List<UUID> people = new ArrayList<>();
        for (int index = 0; index < 50; index++) {
            people.add(UUID.randomUUID());
        }
        AtomicInteger joined = new AtomicInteger();
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService pool = Executors.newFixedThreadPool(16)) {
            List<Future<?>> work = new ArrayList<>();
            for (UUID person : people) {
                for (int tab = 0; tab < 4; tab++) {
                    UUID session = UUID.randomUUID();
                    work.add(pool.submit(() -> {
                        start.await();
                        for (int beat = 0; beat < 20; beat++) {
                            String story = "PRU-" + beat % 3;
                            PresenceChange change = registry.update(workspaceId, presence -> presence.join(
                                    new PresentMember(person, "P", null), session, story, clock.instant(), 10, 500));
                            if (change == PresenceChange.JOINED) {
                                joined.incrementAndGet();
                            }
                        }
                        return null;
                    }));
                }
            }
            start.countDown();
            for (Future<?> future : work) {
                future.get();
            }
        }

        assertThat(joined.get()).isEqualTo(people.size());
        List<Presence> online = registry.update(workspaceId, presence -> presence.others(UUID.randomUUID()));
        assertThat(online).hasSize(people.size());
    }

    @Test
    void workspacesAreIndependentAndAnEmptyOneIsDropped() {
        InMemoryPresenceRegistry registry = new InMemoryPresenceRegistry(clock, WINDOW, 10, 30);
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID person = UUID.randomUUID();
        registry.update(first, presence -> presence.join(new PresentMember(person, "Ana", null), UUID.randomUUID(), null, clock.instant(), 10, 500));
        registry.update(second, presence -> presence.others(person));

        assertThat(registry.workspaces()).containsExactly(first);

        registry.update(first, presence -> presence.remove(person));
        assertThat(registry.workspaces()).isEmpty();
    }

    @Test
    void aTabPastItsHeartbeatLimitIsRefusedUntilTheNextWindow() {
        InMemoryPresenceRegistry registry = new InMemoryPresenceRegistry(clock, WINDOW, 3, 30);
        UUID person = UUID.randomUUID();
        UUID tab = UUID.randomUUID();

        assertThat(List.of(registry.allowHeartbeat(person, tab), registry.allowHeartbeat(person, tab), registry.allowHeartbeat(person, tab),
                registry.allowHeartbeat(person, tab))).containsExactly(true, true, true, false);
        assertThat(registry.allowHeartbeat(person, UUID.randomUUID())).isTrue();

        clock.advance(WINDOW);
        assertThat(registry.allowHeartbeat(person, tab)).isTrue();
    }

    @Test
    void aPersonPastTheirLimitIsRefusedWhateverTheTab() {
        InMemoryPresenceRegistry registry = new InMemoryPresenceRegistry(clock, WINDOW, 10, 5);
        UUID person = UUID.randomUUID();

        for (int index = 0; index < 5; index++) {
            assertThat(registry.allowHeartbeat(person, UUID.randomUUID())).isTrue();
        }
        assertThat(registry.allowHeartbeat(person, UUID.randomUUID())).isFalse();
        assertThat(registry.allowHeartbeat(UUID.randomUUID(), UUID.randomUUID())).isTrue();
    }

    @Test
    void theCountersOfPastWindowsAreCleanedSoTheyCannotPileUp() {
        InMemoryPresenceRegistry registry = new InMemoryPresenceRegistry(clock, WINDOW, 10, 1_000);
        UUID person = UUID.randomUUID();
        for (int index = 0; index < 100; index++) {
            registry.allowHeartbeat(person, UUID.randomUUID());
        }
        assertThat(registry.counters()).isEqualTo(101);

        clock.advance(WINDOW);
        registry.allowHeartbeat(person, UUID.randomUUID());

        assertThat(registry.counters()).isEqualTo(2);
    }

    @Test
    void concurrentHeartbeatsNeverGoPastTheLimit() throws Exception {
        InMemoryPresenceRegistry registry = new InMemoryPresenceRegistry(clock, WINDOW, 25, 1_000);
        UUID person = UUID.randomUUID();
        UUID tab = UUID.randomUUID();
        AtomicInteger allowed = new AtomicInteger();

        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            List<Future<?>> work = new ArrayList<>();
            for (int index = 0; index < 200; index++) {
                work.add(pool.submit(() -> {
                    if (registry.allowHeartbeat(person, tab)) {
                        allowed.incrementAndGet();
                    }
                }));
            }
            for (Future<?> future : work) {
                future.get();
            }
        }

        assertThat(allowed.get()).isEqualTo(25);
    }

    private static final class MovingClock extends Clock {

        private volatile Instant now;

        private MovingClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
