package io.github.arthursouto.prumo.application.port.in.command;

import java.util.UUID;

/** The evidences of a story, those of its subtasks included, or, when subtaskKey is set, only that subtask's. */
public record ListEvidencesQuery(UUID userId, UUID workspaceId, String storyKey, String subtaskKey) {
}
