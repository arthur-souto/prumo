package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.PlanStoryUseCase;
import io.github.arthursouto.prumo.application.port.in.command.PlanStoryCommand;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.model.sprint.Sprint;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;

import java.util.List;

public class PlanStoryService implements PlanStoryUseCase {

    private final StoryLookup stories;
    private final SprintLookup sprints;
    private final StoryRepositoryPort storyRepository;
    private final WorkspaceEvents events;

    public PlanStoryService(StoryLookup stories, SprintLookup sprints, StoryRepositoryPort storyRepository, WorkspaceEvents events) {
        this.stories = stories;
        this.sprints = sprints;
        this.storyRepository = storyRepository;
        this.events = events;
    }

    @Override
    public UserStory execute(PlanStoryCommand command) {
        UserStory story = stories.require(command.userId(), command.workspaceId(), command.key(), Permission.EDIT_STORIES);

        if (command.sprintId() != null) {
            Sprint sprint = sprints.find(command.workspaceId(), command.sprintId());

            if (sprint.isClosed()) {
                throw new BusinessRuleException("A story cannot be planned into a closed sprint");
            }
        }

        story.planInto(command.sprintId());

        UserStory saved = storyRepository.save(story);
        events.batch(command.workspaceId(), Actor.user(command.userId())).storyUpdated(saved, List.of("sprint")).publish();

        return saved;
    }
}
