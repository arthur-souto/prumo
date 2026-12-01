package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.result.SubtaskView;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.SubtaskRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.story.PullRequest;
import io.github.arthursouto.prumo.domain.model.story.Subtask;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class SubtaskLookup {

    private final WorkspaceAccess access;
    private final SubtaskRepositoryPort subtaskRepository;
    private final StoryRepositoryPort storyRepository;

    public SubtaskLookup(WorkspaceAccess access, SubtaskRepositoryPort subtaskRepository, StoryRepositoryPort storyRepository) {
        this.access = access;
        this.subtaskRepository = subtaskRepository;
        this.storyRepository = storyRepository;
    }

    public Workspace workspace(UUID userId, UUID workspaceId, Permission permission) {
        return access.require(userId, workspaceId, permission);
    }

    public Subtask asMember(UUID userId, UUID workspaceId, String key) {
        return require(userId, workspaceId, key, Permission.VIEW);
    }

    public Subtask require(UUID userId, UUID workspaceId, String key, Permission permission) {
        access.require(userId, workspaceId, permission);

        return subtaskRepository.findByWorkspaceIdAndKey(workspaceId, key.toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new ResourceNotFoundException("Subtask not found"));
    }

    public UserStory storyOf(Subtask subtask) {
        return storyRepository.findById(subtask.getStoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Story not found"));
    }

    public SubtaskView view(Subtask subtask) {
        return view(subtask, storyOf(subtask));
    }

    public SubtaskView view(Subtask subtask, UserStory story) {
        List<PullRequest> pullRequests = story.getPullRequests().stream()
                .filter(pullRequest -> subtask.getId().equals(pullRequest.subtaskId()))
                .toList();

        return new SubtaskView(subtask, story.getKey(), pullRequests);
    }
}
