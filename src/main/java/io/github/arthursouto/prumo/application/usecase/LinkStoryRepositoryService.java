package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.LinkStoryRepositoryUseCase;
import io.github.arthursouto.prumo.application.port.in.command.LinkStoryRepositoryCommand;
import io.github.arthursouto.prumo.application.port.out.ConnectedRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;

import java.util.List;

public class LinkStoryRepositoryService implements LinkStoryRepositoryUseCase {

    private final StoryLookup stories;
    private final StoryRepositoryPort storyRepository;
    private final ConnectedRepositoryPort repositoryPort;
    private final WorkspaceEvents events;

    public LinkStoryRepositoryService(StoryLookup stories,
                                      StoryRepositoryPort storyRepository,
                                      ConnectedRepositoryPort repositoryPort,
                                      WorkspaceEvents events) {
        this.stories = stories;
        this.storyRepository = storyRepository;
        this.repositoryPort = repositoryPort;
        this.events = events;
    }

    @Override
    public UserStory execute(LinkStoryRepositoryCommand command) {
        UserStory story = stories.require(command.userId(), command.workspaceId(), command.key(), Permission.EDIT_STORIES);

        if (command.repositoryId() == null) {
            story.unlinkRepository();
        } else {
            repositoryPort.findById(command.repositoryId())
                    .filter(repository -> repository.getWorkspaceId().equals(command.workspaceId()))
                    .orElseThrow(() -> new ResourceNotFoundException("Repository not found"));
            story.linkRepository(command.repositoryId());
        }

        UserStory saved = storyRepository.save(story);
        events.batch(command.workspaceId(), Actor.user(command.userId())).storyUpdated(saved, List.of("repository")).publish();

        return saved;
    }
}
