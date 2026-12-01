package io.github.arthursouto.prumo.infrastructure.adapter.in.scheduler;

import io.github.arthursouto.prumo.application.port.in.CleanOrphanEvidenceFilesUseCase;
import io.github.arthursouto.prumo.application.port.in.OptimizeStoredEvidencesUseCase;
import io.github.arthursouto.prumo.application.port.in.result.OrphanCleanup;
import io.github.arthursouto.prumo.application.port.in.result.StoredOptimization;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * The nightly evidence maintenance: converts the files stored before the WebP conversion existed, then removes the
 * files no evidence points to, including the originals left behind by a conversion that failed halfway.
 */
@Component
public class    EvidenceMaintenance {

    private static final Logger log = LoggerFactory.getLogger(EvidenceMaintenance.class);

    private final OptimizeStoredEvidencesUseCase optimizeStored;
    private final CleanOrphanEvidenceFilesUseCase cleanOrphans;
    private final boolean convertStored;
    private final boolean cleanup;

    public EvidenceMaintenance(OptimizeStoredEvidencesUseCase optimizeStored,
                               CleanOrphanEvidenceFilesUseCase cleanOrphans,
                               @Value("${app.storage.webp.enabled:true}") boolean webp,
                               @Value("${app.storage.webp.convert-stored:true}") boolean convertStored,
                               @Value("${app.storage.cleanup.enabled:true}") boolean cleanup) {
        this.optimizeStored = optimizeStored;
        this.cleanOrphans = cleanOrphans;
        this.convertStored = webp && convertStored;
        this.cleanup = cleanup;
    }

    @Scheduled(cron = "${app.storage.maintenance.cron:0 30 3 * * *}", zone = "${app.storage.maintenance.time-zone:America/Sao_Paulo}")
    public void run() {
        if (convertStored) {
            convert();
        }

        if (cleanup) {
            clean();
        }
    }

    private void convert() {
        StoredOptimization result = optimizeStored.execute();

        if (result.checked() == 0) {
            return;
        }

        log.info("Evidence conversion: {} checked, {} converted to WebP, {} KB saved, {} failed and will be tried again",
                result.checked(), result.converted(), result.bytesSaved() / 1024, result.failed());
    }

    private void clean() {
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
