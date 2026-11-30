package io.github.arthursouto.prumo.application.port.in.result;

/**
 * What a run of the orphan file cleanup did.
 *
 * @param checked how many stored files were old enough to be compared with the database
 * @param removed how many of them had no evidence and were removed
 * @param failed  how many orphans could not be removed; the next run tries again
 * @param skipped true when nothing was looked at because the database has no evidence at all
 */
public record OrphanCleanup(int checked, int removed, int failed, boolean skipped) {

    public static OrphanCleanup skippedRun() {
        return new OrphanCleanup(0, 0, 0, true);
    }
}
