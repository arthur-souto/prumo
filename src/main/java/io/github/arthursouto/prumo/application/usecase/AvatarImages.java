package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.exceptions.EvidenceRejectedException;
import io.github.arthursouto.prumo.application.exceptions.EvidenceRejection;
import io.github.arthursouto.prumo.application.port.out.AvatarRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.ImageOptimizerPort;
import io.github.arthursouto.prumo.application.port.out.MediaTypeDetectorPort;
import io.github.arthursouto.prumo.application.port.out.result.OptimizedImage;
import io.github.arthursouto.prumo.application.port.out.result.StoredAvatar;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

/**
 * Stores the pictures of people and workspaces with the same checks as the evidences: the first bytes must be a PNG,
 * JPEG or WebP image, the size limit is enforced while reading, and the image is re-encoded when that makes it smaller.
 * A stored picture is addressed by {@link #URL_PREFIX} plus its id; any other URL (a GitHub avatar) is left alone.
 */
public class AvatarImages {

    public static final String URL_PREFIX = "/api/v1/avatars/";

    private static final int HEAD_SIZE = 8192;

    private final AvatarRepositoryPort avatarRepository;
    private final MediaTypeDetectorPort detector;
    private final ImageOptimizerPort optimizer;
    private final Clock clock;
    private final long maxSize;

    public AvatarImages(AvatarRepositoryPort avatarRepository,
                        MediaTypeDetectorPort detector,
                        ImageOptimizerPort optimizer,
                        Clock clock,
                        long maxSize) {
        this.avatarRepository = avatarRepository;
        this.detector = detector;
        this.optimizer = optimizer;
        this.clock = clock;
        this.maxSize = maxSize;
    }

    /** Checks and stores the picture, closing the stream, and returns its URL. */
    public String store(InputStream content) {
        try (content) {
            byte[] head = content.readNBytes(HEAD_SIZE);
            String contentType = detector.detect(head)
                    .filter(UploadEvidenceService.ACCEPTED_TYPES::containsKey)
                    .orElseThrow(() -> new EvidenceRejectedException(EvidenceRejection.UNSUPPORTED_TYPE, "Only PNG, JPEG and WebP images are accepted"));
            byte[] original = new LimitedInputStream(new SequenceInputStream(new ByteArrayInputStream(head), content), maxSize).readAllBytes();
            OptimizedImage file = optimizer.optimize(original, contentType)
                    .filter(optimized -> UploadEvidenceService.ACCEPTED_TYPES.containsKey(optimized.contentType()) && optimized.content().length < original.length)
                    .orElseGet(() -> new OptimizedImage(original, contentType));
            UUID id = UUID.randomUUID();

            avatarRepository.save(new StoredAvatar(id, file.content(), file.contentType(), clock.instant()));

            return URL_PREFIX + id;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** Deletes the picture behind the URL when it is one of ours. Never fails: a leftover picture is harmless. */
    public void discard(String url) {
        idOf(url).ifPresent(id -> {
            try {
                avatarRepository.deleteById(id);
            } catch (RuntimeException ignored) {
            }
        });
    }

    static Optional<UUID> idOf(String url) {
        if (url == null || !url.startsWith(URL_PREFIX)) {
            return Optional.empty();
        }

        try {
            return Optional.of(UUID.fromString(url.substring(URL_PREFIX.length())));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }
}
