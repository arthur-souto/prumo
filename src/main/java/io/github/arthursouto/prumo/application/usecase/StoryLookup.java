package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;

import java.util.Locale;
import java.util.UUID;

/** Finds a story of a workspace after checking the caller's permission, so a missing permission wins over a missing story. */
public class StoryLookup {

    private final WorkspaceAccess access;
    private final StoryRepositoryPort storyRepository;

    public StoryLookup(WorkspaceAccess access, StoryRepositoryPort storyRepository) {
        this.access = access;
        this.storyRepository = storyRepository;
    }

    public UserStory require(UUID userId, UUID workspaceId, String key, Permission permission) {
        access.require(userId, workspaceId, permission);
        return find(workspaceId, key);
    }

    public UserStory asMember(UUID userId, UUID workspaceId, String key) {
        return require(userId, workspaceId, key, Permission.VIEW);
    }

    public UserStory asEditor(UUID userId, UUID workspaceId, String key) {
        return require(userId, workspaceId, key, Permission.MANAGE_WORKSPACE);
    }

    private UserStory find(UUID workspaceId, String key) {
        return storyRepository.findByWorkspaceIdAndKey(workspaceId, key.toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new ResourceNotFoundException("Story not found"));
    }
}
