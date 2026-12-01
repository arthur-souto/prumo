package io.github.arthursouto.prumo.domain.model.story;

import java.util.List;

/**
 * The fields of a story that people edit together, as one value: what {@link StoryMerge} compares. Each field is
 * compared whole (a label list or a checklist is one field, not a set of items), and the values are expected already
 * normalised (trimmed, no blank labels), so that two values mean the same thing exactly when they are equal.
 */
public record StoryFields(String title,
                          String description,
                          StoryPriority priority,
                          Integer points,
                          List<String> labels,
                          List<ChecklistItem> criteria) {

    public static StoryFields of(UserStory story) {
        return new StoryFields(story.getTitle(), story.getDescription(), story.getPriority(), story.getStoryPoints(),
                story.getLabels(), story.getAcceptanceCriteria());
    }
}
