package io.github.arthursouto.prumo.application.port.in.result;

import io.github.arthursouto.prumo.domain.model.workspace.Workspace;

import java.util.List;

public record WorkspaceOverview(Workspace workspace, long totalStories, long doneStories, List<MemberFace> members) {
}
