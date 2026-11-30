package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.story.UserStory;

import java.util.UUID;

/** An evidence can only be tied to an acceptance criterion of its own story. */
final class EvidenceCriteria {

    private EvidenceCriteria() {
    }

    static void require(UserStory story, UUID criterionId) {
        if (criterionId != null && story.getAcceptanceCriteria().stream().noneMatch(item -> item.id().equals(criterionId))) {
            throw new ResourceNotFoundException("Acceptance criterion not found");
        }
    }
}
