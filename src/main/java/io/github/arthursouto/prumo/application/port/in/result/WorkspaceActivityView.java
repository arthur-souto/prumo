package io.github.arthursouto.prumo.application.port.in.result;

import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceActivity;

/** An entry with the names resolved: who made the change (with their picture) and whose role changed. */
public record WorkspaceActivityView(WorkspaceActivity activity, String actorName, String actorAvatarUrl, String targetName) {
}
