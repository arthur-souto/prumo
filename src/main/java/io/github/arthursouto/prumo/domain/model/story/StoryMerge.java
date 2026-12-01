package io.github.arthursouto.prumo.domain.model.story;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Three-way merge of a story edit, field by field. {@code base} is what the editor started from, {@code theirs} what is
 * stored now (someone else's changes on top of base) and {@code mine} what the editor is saving. For each field:
 *
 * <table>
 *   <caption>The rule for each field</caption>
 *   <tr><th>Situation</th><th>Result</th></tr>
 *   <tr><td>mine equals base (the editor did not touch it)</td><td>theirs is kept</td></tr>
 *   <tr><td>theirs equals base (nobody else touched it), or mine equals theirs (same change)</td><td>mine is taken</td></tr>
 *   <tr><td>anything else (both changed it, differently)</td><td>conflict</td></tr>
 * </table>
 *
 * <p>Fields are compared whole: two people editing the same description conflict even if they changed different
 * lines; there is no text-level merge. A field with a conflict takes {@code theirs} in {@link Result#fields()}, which
 * is only meaningful when there are no conflicts: callers write nothing when there is one.</p>
 *
 * <p>Pure: no I/O, nothing from the story is changed.</p>
 */
public final class StoryMerge {

    private StoryMerge() {
    }

    /**
     * One field that both changed differently.
     *
     * @param field   title, description, priority, points, labels or criteria
     * @param base    the value the editor started from
     * @param current the value stored now
     * @param mine    the value the editor is saving
     */
    public record Conflict(String field, Object base, Object current, Object mine) {
    }

    public record Result(StoryFields fields, List<Conflict> conflicts) {

        public boolean clean() {
            return conflicts.isEmpty();
        }
    }

    public static Result merge(StoryFields base, StoryFields theirs, StoryFields mine) {
        List<Conflict> conflicts = new ArrayList<>();

        StoryFields merged = new StoryFields(
                pick("title", base.title(), theirs.title(), mine.title(), conflicts),
                pick("description", base.description(), theirs.description(), mine.description(), conflicts),
                pick("priority", base.priority(), theirs.priority(), mine.priority(), conflicts),
                pick("points", base.points(), theirs.points(), mine.points(), conflicts),
                pick("labels", base.labels(), theirs.labels(), mine.labels(), conflicts),
                pick("criteria", base.criteria(), theirs.criteria(), mine.criteria(), conflicts)
        );

        return new Result(merged, List.copyOf(conflicts));
    }

    private static <T> T pick(String field, T base, T theirs, T mine, List<Conflict> conflicts) {
        if (Objects.equals(mine, base)) {
            return theirs;
        }
        if (Objects.equals(theirs, base) || Objects.equals(mine, theirs)) {
            return mine;
        }

        conflicts.add(new Conflict(field, base, theirs, mine));
        return theirs;
    }
}
