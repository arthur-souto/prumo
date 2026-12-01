package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.ListWorkspaceMembersQuery;
import io.github.arthursouto.prumo.application.port.in.result.MemberView;

import java.util.List;

/**
 * The members of a workspace, for any of its members. The e-mail of each member is included: the workspace is a team
 * tool and its members see each other's e-mail. Someone outside the workspace gets 404 and learns nothing.
 */
public interface ListWorkspaceMembersUseCase {

    List<MemberView> execute(ListWorkspaceMembersQuery query);
}
