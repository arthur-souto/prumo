package io.github.arthursouto.prumo.infrastructure.adapter.in.mcp;

import io.github.arthursouto.prumo.application.port.in.GetBoardUseCase;
import io.github.arthursouto.prumo.application.port.in.ListWorkspacesUseCase;
import io.github.arthursouto.prumo.application.port.in.command.GetBoardQuery;
import io.github.arthursouto.prumo.application.port.in.command.ListWorkspacesQuery;
import io.github.arthursouto.prumo.infrastructure.adapter.in.mcp.result.McpBoard;
import io.github.arthursouto.prumo.infrastructure.adapter.in.mcp.result.McpWorkspace;
import io.modelcontextprotocol.common.McpTransportContext;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/** Read-only tools about workspaces. Authorization stays in the use cases: each one checks the caller's membership. */
@Component
public class WorkspaceMcpTools {

    private final ListWorkspacesUseCase listWorkspaces;
    private final GetBoardUseCase getBoard;

    public WorkspaceMcpTools(ListWorkspacesUseCase listWorkspaces, GetBoardUseCase getBoard) {
        this.listWorkspaces = listWorkspaces;
        this.getBoard = getBoard;
    }

    @McpTool(name = "list_workspaces",
            description = "Lists the Prumo workspaces the user belongs to. Call it first to get the workspaceId the other tools need.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    public List<McpWorkspace> listWorkspaces(McpTransportContext context) {
        return listWorkspaces.execute(new ListWorkspacesQuery(McpCaller.userId(context))).stream()
                .map(McpWorkspace::from)
                .toList();
    }

    @McpTool(name = "get_board",
            description = "Reads the Kanban board of a workspace: its columns in order, with ids, and the stories in each one.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    public McpBoard getBoard(McpTransportContext context,
                             @McpToolParam(description = "Workspace id, from list_workspaces") UUID workspaceId) {
        return McpBoard.from(getBoard.execute(new GetBoardQuery(McpCaller.userId(context), workspaceId)));
    }
}
