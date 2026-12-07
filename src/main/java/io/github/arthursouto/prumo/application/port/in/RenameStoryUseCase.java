package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.RenameStoryCommand;
import io.github.arthursouto.prumo.domain.model.story.UserStory;

public interface RenameStoryUseCase {

    UserStory execute(RenameStoryCommand command);
}
