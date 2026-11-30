package io.github.arthursouto.prumo.infrastructure.adapter.in.scheduler;

import io.github.arthursouto.prumo.application.port.in.CleanOrphanEvidenceFilesUseCase;
import io.github.arthursouto.prumo.application.port.in.result.OrphanCleanup;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.storage.cleanup", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OrphanEvidenceFileCleaner {

    private static final Logger log = LoggerFactory.getLogger(OrphanEvidenceFileCleaner.class);

    private final CleanOrphanEvidenceFilesUseCase cleanOrphans;

    public OrphanEvidenceFileCleaner(CleanOrphanEvidenceFilesUseCase cleanOrphans) {
        this.cleanOrphans = cleanOrphans;
    }

    @Scheduled(cron = "${app.storage.cleanup.cron:0 30 3 * * *}", zone = "${app.storage.cleanup.time-zone:America/Sao_Paulo}")
    public void clean() {
        OrphanCleanup result = cleanOrphans.execute();

        if (result.skipped()) {
            log.warn("Evidence orphan cleanup skipped: the database has no evidence, so no stored file was touched");
        } else if (result.failed() > 0) {
            log.warn("Evidence orphan cleanup: {} files checked, {} orphans removed, {} could not be removed",
                    result.checked(), result.removed(), result.failed());
        } else {
            log.info("Evidence orphan cleanup: {} files checked, {} orphans removed", result.checked(), result.removed());
        }
    }
}
