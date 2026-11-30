package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.exceptions.EvidenceRejectedException;
import io.github.arthursouto.prumo.application.exceptions.EvidenceRejection;
import io.github.arthursouto.prumo.application.port.in.UploadEvidenceUseCase;
import io.github.arthursouto.prumo.application.port.in.command.UploadEvidenceCommand;
import io.github.arthursouto.prumo.application.port.in.result.EvidenceView;
import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;
import io.github.arthursouto.prumo.application.port.out.MediaTypeDetectorPort;
import io.github.arthursouto.prumo.domain.model.activity.ActivityType;
import io.github.arthursouto.prumo.domain.model.evidence.Evidence;
import io.github.arthursouto.prumo.domain.model.story.UserStory;

import java.io.ByteArrayInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.io.UncheckedIOException;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;

/**
 * Checks the file by its content, not by what the client claims: the first bytes must be a PNG, JPEG or WebP image and
 * the whole file must fit the size limit. The file is streamed to the storage while its SHA-256 is computed, so it is
 * never held in memory. If the record cannot be saved, the stored file is removed.
 */
public class UploadEvidenceService implements UploadEvidenceUseCase {

    static final Map<String, String> ACCEPTED_TYPES = Map.of(
            "image/png", "png",
            "image/jpeg", "jpg",
            "image/webp", "webp"
    );

    private static final int HEAD_SIZE = 8192;

    private final StoryLookup stories;
    private final EvidenceRepositoryPort evidenceRepository;
    private final EvidenceStoragePort storage;
    private final MediaTypeDetectorPort detector;
    private final EvidenceKeys keys;
    private final EvidenceAuthors authors;
    private final ActivityLog activity;
    private final long maxSize;

    public UploadEvidenceService(StoryLookup stories,
                                 EvidenceRepositoryPort evidenceRepository,
                                 EvidenceStoragePort storage,
                                 MediaTypeDetectorPort detector,
                                 EvidenceKeys keys,
                                 EvidenceAuthors authors,
                                 ActivityLog activity,
                                 long maxSize) {
        this.stories = stories;
        this.evidenceRepository = evidenceRepository;
        this.storage = storage;
        this.detector = detector;
        this.keys = keys;
        this.authors = authors;
        this.activity = activity;
        this.maxSize = maxSize;
    }

    @Override
    public EvidenceView execute(UploadEvidenceCommand command) {
        try (InputStream content = command.content()) {
            UserStory story = stories.asMember(command.userId(), command.workspaceId(), command.storyKey());
            EvidenceCriteria.require(story, command.criterionId());
            byte[] head = content.readNBytes(HEAD_SIZE);
            String contentType = detector.detect(head)
                    .filter(ACCEPTED_TYPES::containsKey)
                    .orElseThrow(() -> new EvidenceRejectedException(EvidenceRejection.UNSUPPORTED_TYPE, "Only PNG, JPEG and WebP images are accepted"));

            MessageDigest digest = sha256();
            LimitedInputStream file = new LimitedInputStream(
                    new DigestInputStream(new SequenceInputStream(new ByteArrayInputStream(head), content), digest), maxSize);
            String key = keys.next(ACCEPTED_TYPES.get(contentType));

            storage.put(key, file, contentType);

            Evidence evidence = Evidence.create(command.workspaceId(), story.getId(), command.criterionId(), key, contentType, file.count(),
                    HexFormat.of().formatHex(digest.digest()), command.userId());

            Evidence saved;

            try {
                saved = evidenceRepository.save(evidence);
            } catch (RuntimeException exception) {
                storage.delete(key);
                throw exception;
            }

            activity.record(saved.getWorkspaceId(), saved.getStoryId(), Actor.user(command.userId()), ActivityType.EVIDENCE_ADDED,
                    null, EvidenceCriteria.text(story, saved.getCriterionId()));

            return authors.view(command.userId(), saved);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /** Counts the bytes read and fails as soon as the file goes over the limit, so the storage discards what it got. */
    private static final class LimitedInputStream extends FilterInputStream {

        private final long limit;
        private long count;

        LimitedInputStream(InputStream in, long limit) {
            super(in);
            this.limit = limit;
        }

        @Override
        public int read() throws IOException {
            int value = super.read();

            if (value != -1) {
                counted(1);
            }

            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int read = super.read(buffer, offset, length);

            if (read > 0) {
                counted(read);
            }

            return read;
        }

        long count() {
            return count;
        }

        private void counted(int bytes) {
            count += bytes;

            if (count > limit) {
                throw new EvidenceRejectedException(EvidenceRejection.TOO_LARGE, "The file is larger than " + limit + " bytes");
            }
        }
    }
}
