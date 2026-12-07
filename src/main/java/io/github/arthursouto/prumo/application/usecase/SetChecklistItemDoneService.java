package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.SetChecklistItemDoneUseCase;
import io.github.arthursouto.prumo.application.port.in.command.SetChecklistItemDoneCommand;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;

import java.util.List;

public class SetChecklistItemDoneService implements SetChecklistItemDoneUseCase {

    private final StoryLookup stories;
    private final StoryRepositoryPort storyRepository;
    private final WorkspaceEvents events;

    public SetChecklistItemDoneService(StoryLookup stories, StoryRepositoryPort storyRepository, WorkspaceEvents events) {
        this.stories = stories;
        this.storyRepository = storyRepository;
        this.events = events;
    }

    @Override
    public UserStory execute(SetChecklistItemDoneCommand command) {
        UserStory story = stories.require(command.userId(), command.workspaceId(), command.key(), Permission.EDIT_STORIES);

        if (!story.setChecklistItemDone(command.itemId(), command.done())) {
            throw new ResourceNotFoundException("Checklist item not found");
        }

        UserStory saved = storyRepository.save(story);
        events.batch(command.workspaceId(), Actor.of(command.source(), command.userId())).storyUpdated(saved, List.of("criteria")).publish();

        return saved;
    }
}
