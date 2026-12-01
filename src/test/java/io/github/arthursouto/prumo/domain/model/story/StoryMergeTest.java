package io.github.arthursouto.prumo.domain.model.story;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.UUID;
import java.util.function.BiFunction;

import static org.assertj.core.api.Assertions.assertThat;

class StoryMergeTest {

    private static final UUID FIRST = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SECOND = UUID.fromString("00000000-0000-0000-0000-000000000002");

    private final StoryFields base = new StoryFields("Title", "Description", StoryPriority.MEDIUM, 3, List.of("api"),
            List.of(new ChecklistItem(FIRST, "works", false)));

    private StoryFields with(StoryFields from, String field, Object value) {
        return switch (field) {
            case "title" -> new StoryFields((String) value, from.description(), from.priority(), from.points(), from.labels(), from.criteria());
            case "description" -> new StoryFields(from.title(), (String) value, from.priority(), from.points(), from.labels(), from.criteria());
            case "priority" -> new StoryFields(from.title(), from.description(), (StoryPriority) value, from.points(), from.labels(), from.criteria());
            case "points" -> new StoryFields(from.title(), from.description(), from.priority(), (Integer) value, from.labels(), from.criteria());
            case "labels" -> new StoryFields(from.title(), from.description(), from.priority(), from.points(), (List<String>) value, from.criteria());
            case "criteria" -> new StoryFields(from.title(), from.description(), from.priority(), from.points(), from.labels(), (List<ChecklistItem>) value);
            default -> throw new IllegalArgumentException(field);
        };
    }

    /** Two different values for each field, none equal to the base's. */
    private Object[] alternatives(String field) {
        return switch (field) {
            case "title" -> new Object[]{"Theirs", "Mine"};
            case "description" -> new Object[]{"Their text", null};
            case "priority" -> new Object[]{StoryPriority.HIGH, StoryPriority.LOW};
            case "points" -> new Object[]{5, null};
            case "labels" -> new Object[]{List.of("api", "web"), List.of()};
            case "criteria" -> new Object[]{List.of(new ChecklistItem(FIRST, "works", true)), List.of(new ChecklistItem(SECOND, "new", false))};
            default -> throw new IllegalArgumentException(field);
        };
    }

    @ParameterizedTest
    @CsvSource({"title", "description", "priority", "points", "labels", "criteria"})
    void aFieldOnlyTheyChangedIsKept(String field) {
        Object theirsValue = alternatives(field)[0];

        StoryMerge.Result result = StoryMerge.merge(base, with(base, field, theirsValue), base);

        assertThat(result.clean()).isTrue();
        assertThat(result.fields()).isEqualTo(with(base, field, theirsValue));
    }

    @ParameterizedTest
    @CsvSource({"title", "description", "priority", "points", "labels", "criteria"})
    void aFieldOnlyIChangedIsTaken(String field) {
        Object mineValue = alternatives(field)[1];

        StoryMerge.Result result = StoryMerge.merge(base, base, with(base, field, mineValue));

        assertThat(result.clean()).isTrue();
        assertThat(result.fields()).isEqualTo(with(base, field, mineValue));
    }

    @ParameterizedTest
    @CsvSource({"title", "description", "priority", "points", "labels", "criteria"})
    void theSameChangeOnBothSidesIsNotAConflict(String field) {
        StoryFields same = with(base, field, alternatives(field)[0]);

        StoryMerge.Result result = StoryMerge.merge(base, same, same);

        assertThat(result.clean()).isTrue();
        assertThat(result.fields()).isEqualTo(same);
    }

    @ParameterizedTest
    @CsvSource({"title", "description", "priority", "points", "labels", "criteria"})
    void differentChangesToTheSameFieldConflictAndReportAllThreeValues(String field) {
        Object theirsValue = alternatives(field)[0];
        Object mineValue = alternatives(field)[1];

        StoryMerge.Result result = StoryMerge.merge(base, with(base, field, theirsValue), with(base, field, mineValue));

        assertThat(result.clean()).isFalse();
        assertThat(result.conflicts()).containsExactly(new StoryMerge.Conflict(field, valueOf(base, field), theirsValue, mineValue));
        // a conflicting field falls back to theirs
        assertThat(result.fields()).isEqualTo(with(base, field, theirsValue));
    }

    private Object valueOf(StoryFields fields, String field) {
        BiFunction<StoryFields, String, Object> read = (f, name) -> switch (name) {
            case "title" -> f.title();
            case "description" -> f.description();
            case "priority" -> f.priority();
            case "points" -> f.points();
            case "labels" -> f.labels();
            default -> f.criteria();
        };
        return read.apply(fields, field);
    }

    @Test
    void differentFieldsMergeAndTheOnesInConflictAreAllListed() {
        StoryFields theirs = with(with(base, "title", "Theirs"), "labels", List.of("api", "web"));
        StoryFields mine = with(with(with(base, "title", "Mine"), "points", 8), "description", "Mine text");

        StoryMerge.Result result = StoryMerge.merge(base, theirs, mine);

        assertThat(result.conflicts()).extracting(StoryMerge.Conflict::field).containsExactly("title");
        assertThat(result.fields().labels()).containsExactly("api", "web");
        assertThat(result.fields().points()).isEqualTo(8);
        assertThat(result.fields().description()).isEqualTo("Mine text");
    }

    @Test
    void nothingChangedAnywhereIsClean() {
        assertThat(StoryMerge.merge(base, base, base).fields()).isEqualTo(base);
    }

    @Test
    void aChecklistIsOneFieldSoDifferentItemsOfItStillConflict() {
        ChecklistItem second = new ChecklistItem(SECOND, "second", false);
        StoryFields theirs = with(base, "criteria", List.of(base.criteria().get(0), second));
        StoryFields mine = with(base, "criteria", List.of(new ChecklistItem(FIRST, "works", true)));

        assertThat(StoryMerge.merge(base, theirs, mine).conflicts()).extracting(StoryMerge.Conflict::field).containsExactly("criteria");
    }
}
