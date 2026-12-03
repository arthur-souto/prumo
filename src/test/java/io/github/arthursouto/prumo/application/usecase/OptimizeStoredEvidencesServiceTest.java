package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.result.StoredOptimization;
import io.github.arthursouto.prumo.application.port.out.ImageOptimizerPort;
import io.github.arthursouto.prumo.application.port.out.result.OptimizedImage;
import io.github.arthursouto.prumo.application.port.out.result.StoredFile;
import io.github.arthursouto.prumo.domain.model.evidence.Evidence;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class OptimizeStoredEvidencesServiceTest {

    private static final byte[] PNG = new byte[100];
    private static final byte[] WEBP = new byte[30];

    private final EvidenceServicesTest.InMemoryEvidenceRepository repository = new EvidenceServicesTest.InMemoryEvidenceRepository();
    private final FlakyStorage storage = new FlakyStorage();

    private static final class FlakyStorage extends InMemoryEvidenceStorage {

        private String unreadable;

        void failReadingOf(String key) {
            unreadable = key;
        }

        @Override
        public StoredFile get(String key) {
            if (key.equals(unreadable)) {
                throw new IllegalStateException("disk error");
            }

            return super.get(key);
        }
    }
    private final EvidenceKeys keys = new EvidenceKeys(Clock.fixed(Instant.parse("2026-12-01T06:30:00Z"), ZoneOffset.UTC));
    private ImageOptimizerPort optimizer = (content, contentType) -> Optional.of(new OptimizedImage(WEBP, "image/webp"));

    private OptimizeStoredEvidencesService service() {
        return new OptimizeStoredEvidencesService(repository, storage, optimizer, keys);
    }

    private Evidence stored(String key, byte[] content, String contentType, boolean optimized) {
        storage.put(key, new ByteArrayInputStream(content), contentType);
        Evidence evidence = Evidence.restore(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, UUID.randomUUID(), key, contentType,
                content.length, UploadEvidenceService.sha256Hex(content), UUID.randomUUID(), Instant.parse("2026-01-10T10:00:00Z"), optimized);
        repository.save(evidence);
        return evidence;
    }

    private Evidence reloaded(Evidence evidence) {
        return repository.findById(evidence.getId()).orElseThrow();
    }

    @Test
    void anOldPngGetsASmallerWebpAndTheOriginalFileIsRemoved() {
        Evidence old = stored("2026/01/old.png", PNG, "image/png", false);

        StoredOptimization result = service().execute();

        Evidence converted = reloaded(old);
        assertThat(result).isEqualTo(new StoredOptimization(1, 1, 0, PNG.length - WEBP.length));
        assertThat(converted.getStorageKey()).matches("2026/12/[0-9a-f-]{36}\\.webp");
        assertThat(converted.getContentType()).isEqualTo("image/webp");
        assertThat(converted.getSize()).isEqualTo(WEBP.length);
        assertThat(converted.getSha256()).isEqualTo(UploadEvidenceService.sha256Hex(WEBP));
        assertThat(converted.isOptimized()).isTrue();
        assertThat(converted.getCriterionId()).isEqualTo(old.getCriterionId());
        assertThat(converted.getCreatedAt()).isEqualTo(old.getCreatedAt());
        assertThat(storage.keys()).containsExactly(converted.getStorageKey());
        assertThat(storage.bytes(converted.getStorageKey())).isEqualTo(WEBP);
    }

    @Test
    void whatDoesNotGetSmallerIsKeptAndMarkedSoItIsNotTriedAgain() {
        optimizer = (content, contentType) -> Optional.of(new OptimizedImage(new byte[content.length], "image/webp"));
        Evidence notSmaller = stored("2026/01/a.png", PNG, "image/png", false);
        optimizer = (content, contentType) -> Optional.empty();
        Evidence notConverted = stored("2026/01/b.jpg", PNG, "image/jpeg", false);

        StoredOptimization first = service().execute();
        StoredOptimization second = service().execute();

        assertThat(first).isEqualTo(new StoredOptimization(2, 0, 0, 0));
        assertThat(second.checked()).isZero();
        assertThat(reloaded(notSmaller).getStorageKey()).isEqualTo("2026/01/a.png");
        assertThat(reloaded(notConverted).isOptimized()).isTrue();
        assertThat(storage.keys()).containsExactlyInAnyOrder("2026/01/a.png", "2026/01/b.jpg");
    }

    @Test
    void evidencesAlreadyThroughTheConversionAreNotLookedAt() {
        List<String> seen = new ArrayList<>();
        optimizer = (content, contentType) -> {
            seen.add(contentType);
            return Optional.empty();
        };
        stored("2026/11/new.webp", WEBP, "image/webp", true);
        stored("2026/11/kept.png", PNG, "image/png", true);

        assertThat(service().execute().checked()).isZero();
        assertThat(seen).isEmpty();
    }

    @Test
    void aRecordWhoseFileIsMissingIsMarkedAndNothingIsStored() {
        Evidence evidence = stored("2026/01/gone.png", PNG, "image/png", false);
        storage.delete("2026/01/gone.png");

        StoredOptimization result = service().execute();

        assertThat(result).isEqualTo(new StoredOptimization(1, 0, 0, 0));
        assertThat(reloaded(evidence).isOptimized()).isTrue();
        assertThat(storage.keys()).isEmpty();
    }

    @Test
    void whenTheEvidenceChangedMeanwhileTheNewFileIsDroppedAndTheRecordIsLeftAlone() {
        Evidence evidence = stored("2026/01/old.png", PNG, "image/png", false);
        optimizer = (content, contentType) -> {
            repository.delete(evidence);
            return Optional.of(new OptimizedImage(WEBP, "image/webp"));
        };

        StoredOptimization result = service().execute();

        assertThat(result.converted()).isZero();
        assertThat(repository.findById(evidence.getId())).isEmpty();
        assertThat(storage.keys()).containsExactly("2026/01/old.png");
    }

    @Test
    void aFailureIsCountedTheRunGoesOnAndTheEvidenceIsTriedAgainNextTime() {
        Evidence unreadable = stored("2026/01/a.png", PNG, "image/png", false);
        Evidence fine = stored("2026/01/b.png", PNG, "image/png", false);
        storage.failReadingOf("2026/01/a.png");

        StoredOptimization result = service().execute();

        assertThat(result).isEqualTo(new StoredOptimization(2, 1, 1, PNG.length - WEBP.length));
        assertThat(reloaded(unreadable).isOptimized()).isFalse();
        assertThat(reloaded(fine).getContentType()).isEqualTo("image/webp");
        assertThat(repository.findNotOptimized(null, 10)).extracting(Evidence::getId).containsExactly(unreadable.getId());
    }

    @Test
    void manyEvidencesAreReadPageByPage() {
        int total = OptimizeStoredEvidencesService.PAGE_SIZE * 2 + 3;
        IntStream.range(0, total).forEach(index -> stored("2026/01/" + index + ".png", PNG, "image/png", false));

        StoredOptimization result = service().execute();

        assertThat(result.checked()).isEqualTo(total);
        assertThat(result.converted()).isEqualTo(total);
        assertThat(storage.keys()).hasSize(total).allMatch(key -> key.endsWith(".webp"));
    }
}
