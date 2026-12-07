package io.github.arthursouto.prumo.infrastructure.adapter.in.mcp;

import io.github.arthursouto.prumo.domain.model.story.SubtaskStatus;

/**
 * The statuses an agent may set. IN_REVIEW is left out on purpose: it belongs to the pull request sync, which moves a
 * subtask there when a pull request opens.
 */
public enum McpSubtaskStatus {
    TO_DO,
    IN_PROGRESS,
    DONE;

    SubtaskStatus toDomain() {
        return SubtaskStatus.valueOf(name());
    }
}
