package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.CleanOrphanEvidenceFilesUseCase;
import io.github.arthursouto.prumo.application.port.in.result.OrphanCleanup;
import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Removes stored files that no evidence points to: leftovers of a removal that failed halfway, or of a database
 * restored without its files. Only files older than the grace period are looked at, because an upload stores the file
 * before saving its record. When the database has no evidence at all, nothing is removed: that is more likely the app
 * pointing at the wrong or an empty database than every file being an orphan.
 */
public class CleanOrphanEvidenceFilesService implements CleanOrphanEvidenceFilesUseCase {

    static final int BATCH_SIZE = 500;

    private final EvidenceRepositoryPort evidenceRepository;
    private final EvidenceStoragePort storage;
    private final Clock clock;
    private final Duration grace;

    public CleanOrphanEvidenceFilesService(EvidenceRepositoryPort evidenceRepository, EvidenceStoragePort storage, Clock clock, Duration grace) {
        this.evidenceRepository = evidenceRepository;
        this.storage = storage;
        this.clock = clock;
        this.grace = grace;
    }

    @Override
    public OrphanCleanup execute() {
        if (evidenceRepository.count() == 0) {
            return OrphanCleanup.skippedRun();
        }

        int checked = 0;
        int removed = 0;
        int failed = 0;

        try (Stream<String> keys = storage.keysStoredBefore(clock.instant().minus(grace))) {
            Iterator<String> iterator = keys.iterator();

            while (iterator.hasNext()) {
                List<String> batch = new ArrayList<>(BATCH_SIZE);

                while (iterator.hasNext() && batch.size() < BATCH_SIZE) {
                    batch.add(iterator.next());
                }

                Set<String> referenced = evidenceRepository.findExistingKeys(batch);
                checked += batch.size();

                for (String key : batch) {
                    if (referenced.contains(key)) {
                        continue;
                    }

                    try {
                        storage.delete(key);
                        removed++;
                    } catch (RuntimeException exception) {
                        failed++;
                    }
                }
            }
        }

        return new OrphanCleanup(checked, removed, failed, false);
    }
}
