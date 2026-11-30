package io.github.arthursouto.prumo.infrastructure.adapter.out.storage;

import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;
import io.github.arthursouto.prumo.application.port.out.result.StoredFile;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * What every evidence storage driver promises ({@link EvidenceStoragePort}). A new driver extends this class and only
 * says how to build a fresh, empty instance; see docs/storage-de-evidencias.md.
 */
abstract class EvidenceStorageContractTest {

    protected EvidenceStoragePort storage;

    /** A new, empty storage for each test. */
    protected abstract EvidenceStoragePort createStorage() throws Exception;

    @BeforeEach
    void createIt() throws Exception {
        storage = createStorage();
    }

    protected static InputStream bytes(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    protected static String read(StoredFile file) throws IOException {
        try (InputStream content = file.content()) {
            return new String(content.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** Hands out some bytes and then fails, as the size limit does in the middle of an upload. */
    protected static InputStream failingAfter(String text) {
        return new FilterInputStream(bytes(text)) {
            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                int read = super.read(buffer, offset, length);

                if (read == -1) {
                    throw new IllegalStateException("the upload went over the limit");
                }

                return read;
            }

            @Override
            public int read() throws IOException {
                int read = super.read();

                if (read == -1) {
                    throw new IllegalStateException("the upload went over the limit");
                }

                return read;
            }
        };
    }

    @Test
    void readsBackWhatWasStoredWithItsSize() throws Exception {
        storage.put("2026/11/first.png", bytes("image bytes"), "image/png");

        StoredFile file = storage.get("2026/11/first.png");

        assertThat(file.size()).isEqualTo(11);
        assertThat(read(file)).isEqualTo("image bytes");
    }

    @Test
    void keysAreIndependent() throws Exception {
        storage.put("2026/11/a.png", bytes("a"), "image/png");
        storage.put("2026/12/a.png", bytes("b"), "image/png");

        assertThat(read(storage.get("2026/11/a.png"))).isEqualTo("a");
        assertThat(read(storage.get("2026/12/a.png"))).isEqualTo("b");
    }

    @Test
    void aMissingKeyIsADomainNotFound() {
        assertThatThrownBy(() -> storage.get("2026/11/missing.png")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deletingRemovesTheFileAndDeletingAgainIsNotAnError() {
        storage.put("2026/11/gone.png", bytes("x"), "image/png");

        storage.delete("2026/11/gone.png");
        storage.delete("2026/11/gone.png");
        storage.delete("2026/11/never-stored.png");

        assertThatThrownBy(() -> storage.get("2026/11/gone.png")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void aStreamThatFailsMidwayLeavesNothingUnderTheKey() {
        assertThatThrownBy(() -> storage.put("2026/11/partial.png", failingAfter("half of a file"), "image/png"))
                .isInstanceOf(IllegalStateException.class);

        assertThatThrownBy(() -> storage.get("2026/11/partial.png")).isInstanceOf(ResourceNotFoundException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "../escape.png", "2026/../../escape.png", "/etc/passwd", "2026/11/../../../escape.png"})
    void keysThatWouldEscapeTheStorageAreRejected(String key) {
        assertThatThrownBy(() -> storage.put(key, bytes("x"), "image/png")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.get(key)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.delete(key)).isInstanceOf(IllegalArgumentException.class);
    }

    private List<String> keysStoredBefore(Instant cutoff) {
        try (Stream<String> keys = storage.keysStoredBefore(cutoff)) {
            return keys.toList();
        }
    }

    @Test
    void listsTheKeysStoredBeforeTheCutoffSoTheyCanBeRemoved() {
        storage.put("2026/11/a.png", bytes("a"), "image/png");
        storage.put("2026/12/b.png", bytes("b"), "image/png");
        Instant later = Instant.now().plus(Duration.ofHours(1));

        assertThat(keysStoredBefore(later)).containsExactlyInAnyOrder("2026/11/a.png", "2026/12/b.png");
        assertThat(keysStoredBefore(Instant.now().minus(Duration.ofHours(1)))).isEmpty();

        keysStoredBefore(later).forEach(storage::delete);

        assertThat(keysStoredBefore(later)).isEmpty();
        assertThatThrownBy(() -> storage.get("2026/11/a.png")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void anEmptyStorageListsNothing() {
        assertThat(keysStoredBefore(Instant.now().plus(Duration.ofDays(1)))).isEmpty();
    }

    @Test
    void aSignedUrlIsOptionalButNeverFails() {
        storage.put("2026/11/signed.png", bytes("x"), "image/png");

        assertThat(storage.signedUrl("2026/11/signed.png", Duration.ofMinutes(5))).isNotNull();
    }
}
