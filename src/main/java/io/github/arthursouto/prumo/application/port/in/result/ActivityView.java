package io.github.arthursouto.prumo.application.port.in.result;

import io.github.arthursouto.prumo.domain.model.activity.Activity;

/** An entry with the names resolved: the actor (with their picture) and, for an assignment, the previous and new assignee. */
public record ActivityView(Activity activity, String actorName, String actorAvatarUrl, String fromLabel, String toLabel) {
}
