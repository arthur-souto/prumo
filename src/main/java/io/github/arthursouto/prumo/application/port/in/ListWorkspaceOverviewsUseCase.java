package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.ListWorkspaceOverviewsQuery;
import io.github.arthursouto.prumo.application.port.in.result.WorkspaceOverview;

import java.util.List;

public interface ListWorkspaceOverviewsUseCase {

    List<WorkspaceOverview> execute(ListWorkspaceOverviewsQuery query);
}
