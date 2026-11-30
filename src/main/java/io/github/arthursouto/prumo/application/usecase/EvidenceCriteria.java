package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.story.ChecklistItem;
import io.github.arthursouto.prumo.domain.model.story.UserStory;

import java.util.UUID;

/** An evidence can only be tied to an acceptance criterion of its own story. */
final class EvidenceCriteria {

    private EvidenceCriteria() {
    }

    /** The criterion's text as the history shows it, or null when there is none (or it was removed). */
    static String text(UserStory story, UUID criterionId) {
        if (criterionId == null) {
            return null;
        }

        return story.getAcceptanceCriteria().stream()
                .filter(item -> item.id().equals(criterionId))
                .map(ChecklistItem::text)
                .findFirst()
                .orElse(null);
    }

    static void require(UserStory story, UUID criterionId) {
        if (criterionId != null && story.getAcceptanceCriteria().stream().noneMatch(item -> item.id().equals(criterionId))) {
            throw new ResourceNotFoundException("Acceptance criterion not found");
        }
    }
}
