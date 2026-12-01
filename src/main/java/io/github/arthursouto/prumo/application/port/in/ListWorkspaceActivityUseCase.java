package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.ListWorkspaceActivityQuery;
import io.github.arthursouto.prumo.application.port.in.result.WorkspaceActivityView;

import java.util.List;

/**
 * The administrative history of a workspace (role changes), newest first and at most 100 entries, like the history of
 * a story. It is an administrative record, readable only with {@code MANAGE_MEMBERS}:
 * <ul>
 *     <li>a {@code MEMBER} or {@code VIEWER}: 403 {@code PERMISSION_DENIED}; outside the workspace: 404;</li>
 *     <li>names and pictures are resolved when read; a user who no longer exists comes back with a null name.</li>
 * </ul>
 */
public interface ListWorkspaceActivityUseCase {

    List<WorkspaceActivityView> execute(ListWorkspaceActivityQuery query);
}
