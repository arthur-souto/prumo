package io.github.arthursouto.prumo.application.port.out;

import io.github.arthursouto.prumo.application.port.out.result.StoredFile;

import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Where the evidence files live. The use cases only see this contract; the driver (local disk by default, an object
 * store such as S3 in the future) is picked by configuration, so nothing in the domain or the use cases changes with it.
 *
 * <p>A key is relative and opaque: the use cases generate it (for example {@code 2026/11/<uuid>.png}) and the driver
 * maps it to its own addressing. A driver must reject any key that would escape its storage area.
 */
public interface EvidenceStoragePort {

    /**
     * Stores the whole stream under the key. The write is atomic: on failure, including an exception thrown by the
     * stream itself, nothing is left under the key. The caller closes the stream.
     */
    void put(String key, InputStream content, String contentType);

    /**
     * Opens the stored file; the caller closes the stream.
     *
     * @throws io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException when nothing is stored under the key
     */
    StoredFile get(String key);

    /** Removes the file. Removing a key that holds nothing is not an error. */
    void delete(String key);

    /**
     * Every key stored before the cutoff, including leftovers of interrupted writes, so that the orphan cleanup can
     * compare them with the database. Each key can be passed to {@link #delete(String)}. The caller closes the stream.
     */
    Stream<String> keysStoredBefore(Instant cutoff);

    /**
     * A temporary URL the browser can download the file from directly, for drivers that support it (presigned URLs in
     * S3, for example). When empty, the API streams the file itself.
     */
    default Optional<URI> signedUrl(String key, Duration ttl) {
        return Optional.empty();
    }
}
