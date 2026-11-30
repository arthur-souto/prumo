package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;
import io.github.arthursouto.prumo.application.port.out.result.StoredFile;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * An evidence storage kept in memory. The use case tests run on it, which shows that they need nothing from the disk;
 * it also passes the same contract test as the real drivers. With a base URL it hands out signed URLs, like S3 would.
 * Each file remembers when it was stored, by the clock given to {@link #at(Clock)}.
 */
public class InMemoryEvidenceStorage implements EvidenceStoragePort {

    private final Map<String, byte[]> files = new ConcurrentHashMap<>();
    private final Map<String, Instant> storedAt = new ConcurrentHashMap<>();
    private final URI signedBase;
    private Clock clock = Clock.systemUTC();

    public InMemoryEvidenceStorage() {
        this(null);
    }

    private InMemoryEvidenceStorage(URI signedBase) {
        this.signedBase = signedBase;
    }

    public static InMemoryEvidenceStorage signingUrlsUnder(URI base) {
        return new InMemoryEvidenceStorage(base);
    }

    /** Files stored from now on are dated by this clock. */
    public InMemoryEvidenceStorage at(Clock clock) {
        this.clock = clock;
        return this;
    }

    @Override
    public void put(String key, InputStream content, String contentType) {
        check(key);

        try {
            files.put(key, content.readAllBytes());
            storedAt.put(key, clock.instant());
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    @Override
    public StoredFile get(String key) {
        check(key);
        byte[] bytes = files.get(key);

        if (bytes == null) {
            throw new ResourceNotFoundException("Evidence file not found");
        }

        return new StoredFile(new ByteArrayInputStream(bytes), bytes.length);
    }

    @Override
    public void delete(String key) {
        check(key);
        files.remove(key);
        storedAt.remove(key);
    }

    @Override
    public Stream<String> keysStoredBefore(Instant cutoff) {
        return Map.copyOf(storedAt).entrySet().stream()
                .filter(entry -> entry.getValue().isBefore(cutoff))
                .map(Map.Entry::getKey);
    }

    @Override
    public Optional<URI> signedUrl(String key, Duration ttl) {
        return signedBase == null ? Optional.empty() : Optional.of(signedBase.resolve(key + "?expires=" + ttl.toSeconds()));
    }

    public Set<String> keys() {
        return Set.copyOf(files.keySet());
    }

    public byte[] bytes(String key) {
        return files.get(key);
    }

    private static void check(String key) {
        if (key == null || key.isBlank() || key.startsWith("/") || key.contains("..") || key.contains("\\")) {
            throw new IllegalArgumentException("Invalid storage key");
        }
    }
}
