package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.RenameStoryUseCase;
import io.github.arthursouto.prumo.application.port.in.UpdateStoryUseCase;
import io.github.arthursouto.prumo.application.port.in.command.ChecklistInput;
import io.github.arthursouto.prumo.application.port.in.command.RenameStoryCommand;
import io.github.arthursouto.prumo.application.port.in.command.UpdateStoryCommand;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;

import java.util.List;

/**
 * Changes the title and nothing else. {@link UpdateStoryUseCase} replaces every editable field, so this reads the story
 * and sends every other field back as it is, with each criterion's id (evidence is linked to it) and the version it
 * read. The values it read go along as the base of the edit: if someone changes another field in the meantime, the
 * merge keeps their change; if someone changes the title too, the edit is refused with a conflict and nothing is
 * written. The permission, the history and the live event are the ones of the edit.
 */
public class RenameStoryService implements RenameStoryUseCase {

    private final StoryLookup stories;
    private final UpdateStoryUseCase updateStory;

    public RenameStoryService(StoryLookup stories, UpdateStoryUseCase updateStory) {
        this.stories = stories;
        this.updateStory = updateStory;
    }

    @Override
    public UserStory execute(RenameStoryCommand command) {
        UserStory story = stories.require(command.userId(), command.workspaceId(), command.key(), Permission.EDIT_STORIES);
        List<ChecklistInput> criteria = story.getAcceptanceCriteria().stream()
                .map(item -> new ChecklistInput(item.id(), item.text(), item.done()))
                .toList();
        UpdateStoryCommand.Base base = new UpdateStoryCommand.Base(story.getTitle(), story.getDescription(), story.getPriority(),
                story.getStoryPoints(), story.getLabels(), criteria);

        return updateStory.execute(new UpdateStoryCommand(
                command.userId(), command.workspaceId(), command.key(), command.title(), story.getDescription(),
                story.getPriority(), story.getStoryPoints(), story.getLabels(), criteria, story.getVersion(), base,
                command.source()));
    }
}
