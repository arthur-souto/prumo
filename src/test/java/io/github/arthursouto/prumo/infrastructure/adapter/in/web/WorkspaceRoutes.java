package io.github.arthursouto.prumo.infrastructure.adapter.in.web;

import io.github.arthursouto.prumo.domain.model.workspace.Permission;

import java.util.List;

/**
 * Every route under {@code /api/v1/workspaces/{id}} and the permission its use case requires. A new route that is not
 * listed here fails {@code WorkspaceRouteInventoryIT}, so nobody ships a workspace route without deciding who may call it.
 */
public final class WorkspaceRoutes {

    public record Route(String method, String path, Permission permission) {

        public String key() {
            return method + " " + path;
        }
    }

    private static final String W = "/api/v1/workspaces/{workspaceId}";
    private static final String ID = "/api/v1/workspaces/{id}";

    public static final List<Route> ALL = List.of(
            route("GET", ID, Permission.VIEW),
            route("PUT", ID, Permission.MANAGE_WORKSPACE),
            route("DELETE", ID, Permission.DELETE_WORKSPACE),
            route("POST", ID + "/avatar", Permission.MANAGE_WORKSPACE),
            route("DELETE", ID + "/avatar", Permission.MANAGE_WORKSPACE),

            route("GET", W + "/board", Permission.VIEW),
            route("PUT", W + "/board/settings", Permission.MANAGE_WORKSPACE),
            route("POST", W + "/board/columns", Permission.MANAGE_WORKSPACE),
            route("PUT", W + "/board/columns/{columnId}", Permission.MANAGE_WORKSPACE),
            route("PUT", W + "/board/columns/order", Permission.MANAGE_WORKSPACE),
            route("DELETE", W + "/board/columns/{columnId}", Permission.MANAGE_WORKSPACE),

            route("POST", W + "/stories", Permission.EDIT_STORIES),
            route("GET", W + "/stories", Permission.VIEW),
            route("GET", W + "/stories/{key}", Permission.VIEW),
            route("PUT", W + "/stories/{key}", Permission.EDIT_STORIES),
            route("DELETE", W + "/stories/{key}", Permission.DELETE_STORIES),
            route("PATCH", W + "/stories/{key}/checklist/{itemId}", Permission.EDIT_STORIES),
            route("PUT", W + "/stories/{key}/move", Permission.EDIT_STORIES),
            route("PUT", W + "/stories/{key}/repository", Permission.EDIT_STORIES),
            route("PUT", W + "/stories/{key}/assignee", Permission.EDIT_STORIES),
            route("POST", W + "/stories/{key}/new-repository", Permission.MANAGE_WORKSPACE),
            route("PUT", W + "/stories/{key}/sprint", Permission.EDIT_STORIES),
            route("GET", W + "/stories/{key}/activity", Permission.VIEW),
            route("GET", W + "/activity", Permission.MANAGE_MEMBERS),

            route("POST", W + "/stories/{storyKey}/subtasks", Permission.EDIT_STORIES),
            route("GET", W + "/stories/{storyKey}/subtasks", Permission.VIEW),
            route("GET", W + "/subtasks/{key}", Permission.VIEW),
            route("PUT", W + "/subtasks/{key}", Permission.EDIT_STORIES),
            route("PUT", W + "/subtasks/{key}/status", Permission.EDIT_STORIES),
            route("DELETE", W + "/subtasks/{key}", Permission.EDIT_STORIES),
            route("GET", W + "/subtasks/{key}/branch-suggestion", Permission.VIEW),
            route("POST", W + "/subtasks/{key}/branch", Permission.EDIT_STORIES),
            route("GET", W + "/subtasks/{key}/activity", Permission.VIEW),

            route("GET", W + "/stories/{key}/comments", Permission.VIEW),
            route("POST", W + "/stories/{key}/comments", Permission.COMMENT),
            route("GET", W + "/subtasks/{key}/comments", Permission.VIEW),
            route("POST", W + "/subtasks/{key}/comments", Permission.COMMENT),
            route("PUT", W + "/comments/{commentId}", Permission.COMMENT),
            route("DELETE", W + "/comments/{commentId}", Permission.COMMENT),

            route("POST", W + "/stories/{key}/evidences", Permission.EDIT_STORIES),
            route("GET", W + "/stories/{key}/evidences", Permission.VIEW),
            route("POST", W + "/subtasks/{key}/evidences", Permission.EDIT_STORIES),
            route("GET", W + "/subtasks/{key}/evidences", Permission.VIEW),
            route("GET", W + "/evidences/{evidenceId}", Permission.VIEW),
            route("GET", W + "/evidences/{evidenceId}/content", Permission.VIEW),
            route("PUT", W + "/evidences/{evidenceId}/criterion", Permission.EDIT_STORIES),
            route("DELETE", W + "/evidences/{evidenceId}/criterion", Permission.EDIT_STORIES),
            route("DELETE", W + "/evidences/{evidenceId}", Permission.EDIT_STORIES),

            route("GET", W + "/sprints", Permission.VIEW),
            route("GET", W + "/sprints/velocity", Permission.VIEW),
            route("GET", W + "/sprints/{sprintId}", Permission.VIEW),
            route("GET", W + "/sprints/{sprintId}/metrics", Permission.VIEW),
            route("POST", W + "/sprints", Permission.MANAGE_WORKSPACE),
            route("PUT", W + "/sprints/{sprintId}", Permission.MANAGE_WORKSPACE),
            route("POST", W + "/sprints/{sprintId}/start", Permission.MANAGE_WORKSPACE),
            route("POST", W + "/sprints/{sprintId}/close", Permission.MANAGE_WORKSPACE),
            route("DELETE", W + "/sprints/{sprintId}", Permission.MANAGE_WORKSPACE),

            route("GET", W + "/repositories", Permission.VIEW),
            route("POST", W + "/repositories", Permission.MANAGE_WORKSPACE),
            route("DELETE", W + "/repositories/{repositoryId}", Permission.MANAGE_WORKSPACE),
            route("PUT", W + "/repositories/{repositoryId}/connector", Permission.MANAGE_WORKSPACE),
            route("POST", W + "/repositories/sync", Permission.EDIT_STORIES),

            route("GET", W + "/members", Permission.VIEW),
            route("DELETE", W + "/members/me", Permission.VIEW),
            route("DELETE", W + "/members/{userId}", Permission.MANAGE_MEMBERS),
            route("PUT", W + "/members/{userId}/role", Permission.MANAGE_MEMBERS),
            route("POST", W + "/members/invites", Permission.MANAGE_MEMBERS),
            route("GET", W + "/members/invites", Permission.MANAGE_MEMBERS),
            route("POST", W + "/members/invites/{inviteId}/reissue", Permission.MANAGE_MEMBERS),
            route("DELETE", W + "/members/invites/{inviteId}", Permission.MANAGE_MEMBERS),

            route("GET", W + "/realtime", Permission.VIEW),
            route("POST", W + "/presence/heartbeat", Permission.VIEW)
    );

    private WorkspaceRoutes() {
    }

    private static Route route(String method, String path, Permission permission) {
        return new Route(method, path, permission);
    }
}
