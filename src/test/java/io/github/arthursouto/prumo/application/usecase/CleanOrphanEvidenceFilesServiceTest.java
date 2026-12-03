package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.result.OrphanCleanup;
import io.github.arthursouto.prumo.domain.model.evidence.Evidence;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class CleanOrphanEvidenceFilesServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-30T06:30:00Z");
    private static final Duration GRACE = Duration.ofDays(1);

    private final EvidenceServicesTest.InMemoryEvidenceRepository repository = new EvidenceServicesTest.InMemoryEvidenceRepository();
    private final InMemoryEvidenceStorage storage = new InMemoryEvidenceStorage();
    private final CleanOrphanEvidenceFilesService cleanup =
            new CleanOrphanEvidenceFilesService(repository, storage, Clock.fixed(NOW, ZoneOffset.UTC), GRACE);

    private void store(String key, Instant when) {
        storage.at(Clock.fixed(when, ZoneOffset.UTC)).put(key, new ByteArrayInputStream(new byte[]{1}), "image/png");
    }

    private void record(String key) {
        repository.save(Evidence.create(UUID.randomUUID(), UUID.randomUUID(), null, null, key, "image/png", 1, "a".repeat(64), UUID.randomUUID()));
    }

    @Test
    void oldFilesWithoutAnEvidenceAreRemovedAndTheRestIsKept() {
        Instant old = NOW.minus(Duration.ofDays(3));
        store("2026/11/referenced.png", old);
        store("2026/11/orphan.png", old);
        store("2026/11/.upload-123.tmp", old);
        store("2026/11/young-orphan.png", NOW.minus(Duration.ofHours(2)));
        record("2026/11/referenced.png");

        OrphanCleanup result = cleanup.execute();

        assertThat(storage.keys()).containsExactlyInAnyOrder("2026/11/referenced.png", "2026/11/young-orphan.png");
        assertThat(result).isEqualTo(new OrphanCleanup(3, 2, 0, false));
    }

    @Test
    void aFileJustInsideTheGracePeriodIsKept() {
        store("2026/11/at-the-limit.png", NOW.minus(GRACE));
        store("2026/11/just-older.png", NOW.minus(GRACE).minusSeconds(1));
        record("2026/11/other.png");

        cleanup.execute();

        assertThat(storage.keys()).containsExactly("2026/11/at-the-limit.png");
    }

    @Test
    void anEmptyDatabaseRemovesNothing() {
        store("2026/11/orphan.png", NOW.minus(Duration.ofDays(30)));

        OrphanCleanup result = cleanup.execute();

        assertThat(result.skipped()).isTrue();
        assertThat(storage.keys()).containsExactly("2026/11/orphan.png");
    }

    @Test
    void manyFilesAreComparedWithTheDatabaseInBatches() {
        Instant old = NOW.minus(Duration.ofDays(2));
        int total = CleanOrphanEvidenceFilesService.BATCH_SIZE * 2 + 10;
        IntStream.range(0, total).forEach(index -> {
            String key = "2026/11/file-" + index + ".png";
            store(key, old);
            if (index % 2 == 0) {
                record(key);
            }
        });

        OrphanCleanup result = cleanup.execute();

        assertThat(repository.lookups).isEqualTo(3);
        assertThat(result.checked()).isEqualTo(total);
        assertThat(result.removed()).isEqualTo(total / 2);
        assertThat(storage.keys()).containsExactlyInAnyOrderElementsOf(
                IntStream.range(0, total).filter(index -> index % 2 == 0).mapToObj(index -> "2026/11/file-" + index + ".png").toList());
    }

    @Test
    void aFileThatCannotBeRemovedIsCountedAndTheRunGoesOn() {
        Instant old = NOW.minus(Duration.ofDays(2));
        InMemoryEvidenceStorage failing = new InMemoryEvidenceStorage() {
            @Override
            public void delete(String key) {
                if (key.endsWith("stuck.png")) {
                    throw new IllegalStateException("disk error");
                }
                super.delete(key);
            }
        };
        failing.at(Clock.fixed(old, ZoneOffset.UTC));
        failing.put("2026/11/stuck.png", new ByteArrayInputStream(new byte[]{1}), "image/png");
        failing.put("2026/11/orphan.png", new ByteArrayInputStream(new byte[]{1}), "image/png");
        record("2026/11/other.png");

        OrphanCleanup result = new CleanOrphanEvidenceFilesService(repository, failing, Clock.fixed(NOW, ZoneOffset.UTC), GRACE).execute();

        assertThat(result).isEqualTo(new OrphanCleanup(2, 1, 1, false));
        assertThat(failing.keys()).containsExactly("2026/11/stuck.png");
    }
}
