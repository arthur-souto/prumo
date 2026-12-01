package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import io.github.arthursouto.prumo.application.port.in.ListActivityUseCase;
import io.github.arthursouto.prumo.application.port.in.ListWorkspaceActivityUseCase;
import io.github.arthursouto.prumo.application.port.in.command.ListActivityQuery;
import io.github.arthursouto.prumo.application.port.in.command.ListWorkspaceActivityQuery;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.api.ActivityApi;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.ActivityResponse;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.WorkspaceActivityResponse;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class ActivityController implements ActivityApi {

    private final ListActivityUseCase listActivity;
    private final ListWorkspaceActivityUseCase listWorkspaceActivity;

    public ActivityController(ListActivityUseCase listActivity, ListWorkspaceActivityUseCase listWorkspaceActivity) {
        this.listActivity = listActivity;
        this.listWorkspaceActivity = listWorkspaceActivity;
    }

    @Override
    public List<ActivityResponse> ofStory(Authentication authentication, UUID workspaceId, String key) {
        return listActivity.execute(ListActivityQuery.ofStory(userId(authentication), workspaceId, key)).stream()
                .map(ActivityResponse::from)
                .toList();
    }

    @Override
    public List<ActivityResponse> ofSubtask(Authentication authentication, UUID workspaceId, String key) {
        return listActivity.execute(ListActivityQuery.ofSubtask(userId(authentication), workspaceId, key)).stream()
                .map(ActivityResponse::from)
                .toList();
    }

    @Override
    public List<WorkspaceActivityResponse> ofWorkspace(Authentication authentication, UUID workspaceId) {
        return listWorkspaceActivity.execute(new ListWorkspaceActivityQuery(userId(authentication), workspaceId)).stream()
                .map(WorkspaceActivityResponse::from)
                .toList();
    }

    private static UUID userId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
