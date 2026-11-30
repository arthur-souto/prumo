package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.OptimizeStoredEvidencesUseCase;
import io.github.arthursouto.prumo.application.port.in.result.StoredOptimization;
import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;
import io.github.arthursouto.prumo.application.port.out.ImageOptimizerPort;
import io.github.arthursouto.prumo.application.port.out.result.OptimizedImage;
import io.github.arthursouto.prumo.application.port.out.result.StoredFile;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.evidence.Evidence;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Converts the files stored before the conversion existed, with the same rules as an upload: only when the result is
 * smaller. The new file is stored first, then the record is pointed at it only if it still points at the old one, and
 * only then is the old file removed; a failure in between leaves at most an orphan file, which the cleanup removes.
 * An evidence that is not converted is marked anyway, so it is not looked at again; one that fails is tried again on
 * the next run.
 */
public class OptimizeStoredEvidencesService implements OptimizeStoredEvidencesUseCase {

    static final int PAGE_SIZE = 50;

    private final EvidenceRepositoryPort evidenceRepository;
    private final EvidenceStoragePort storage;
    private final ImageOptimizerPort optimizer;
    private final EvidenceKeys keys;

    public OptimizeStoredEvidencesService(EvidenceRepositoryPort evidenceRepository,
                                          EvidenceStoragePort storage,
                                          ImageOptimizerPort optimizer,
                                          EvidenceKeys keys) {
        this.evidenceRepository = evidenceRepository;
        this.storage = storage;
        this.optimizer = optimizer;
        this.keys = keys;
    }

    @Override
    public StoredOptimization execute() {
        int checked = 0;
        int converted = 0;
        int failed = 0;
        long bytesSaved = 0;
        UUID after = null;
        List<Evidence> page;

        while (!(page = evidenceRepository.findNotOptimized(after, PAGE_SIZE)).isEmpty()) {
            for (Evidence evidence : page) {
                after = evidence.getId();
                checked++;

                try {
                    long saved = optimize(evidence);

                    if (saved > 0) {
                        converted++;
                        bytesSaved += saved;
                    }
                } catch (RuntimeException exception) {
                    failed++;
                }
            }
        }

        return new StoredOptimization(checked, converted, failed, bytesSaved);
    }

    private long optimize(Evidence evidence) {
        Optional<byte[]> stored = read(evidence.getStorageKey());

        if (stored.isEmpty()) {
            evidenceRepository.markOptimized(evidence.getId());
            return 0;
        }

        byte[] original = stored.get();
        Optional<OptimizedImage> smaller = optimizer.optimize(original, evidence.getContentType())
                .filter(image -> UploadEvidenceService.ACCEPTED_TYPES.containsKey(image.contentType()) && image.content().length < original.length);

        if (smaller.isEmpty()) {
            evidenceRepository.markOptimized(evidence.getId());
            return 0;
        }

        OptimizedImage image = smaller.get();
        String newKey = keys.next(UploadEvidenceService.ACCEPTED_TYPES.get(image.contentType()));
        storage.put(newKey, new ByteArrayInputStream(image.content()), image.contentType());
        boolean replaced;

        try {
            replaced = evidenceRepository.replaceFile(evidence.getId(), evidence.getStorageKey(), newKey, image.contentType(),
                    image.content().length, UploadEvidenceService.sha256Hex(image.content()));
        } catch (RuntimeException exception) {
            storage.delete(newKey);
            throw exception;
        }

        if (!replaced) {
            storage.delete(newKey);
            return 0;
        }

        storage.delete(evidence.getStorageKey());
        return original.length - image.content().length;
    }

    private Optional<byte[]> read(String key) {
        try {
            StoredFile file = storage.get(key);

            try (InputStream content = file.content()) {
                return Optional.of(content.readAllBytes());
            }
        } catch (ResourceNotFoundException missing) {
            return Optional.empty();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
