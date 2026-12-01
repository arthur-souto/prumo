package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.exceptions.StoryVersionConflictException;
import io.github.arthursouto.prumo.application.port.in.UpdateStoryUseCase;
import io.github.arthursouto.prumo.application.port.in.command.UpdateStoryCommand;
import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.StoryChangedException;
import io.github.arthursouto.prumo.domain.model.activity.ActivityType;
import io.github.arthursouto.prumo.domain.model.story.ChecklistItem;
import io.github.arthursouto.prumo.domain.model.story.StoryPriority;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Edits a story's fields. The edit says which version of the story it started from: if the story has changed since, it
 * is not applied and the caller gets a {@link StoryVersionConflictException} with the story as it is now. Losing a race
 * at the moment of saving (someone saved between the read and the write) is handled the same way: the story is read
 * again, up to {@link #MAX_ATTEMPTS} times, and the check starts over against what is stored now.
 */
public class UpdateStoryService implements UpdateStoryUseCase {

    private static final int MAX_ATTEMPTS = 3;

    private final StoryLookup stories;
    private final StoryRepositoryPort storyRepository;
    private final ActivityLog activity;
    private final EvidenceRepositoryPort evidenceRepository;
    private final WorkspaceEvents events;

    public UpdateStoryService(StoryLookup stories, StoryRepositoryPort storyRepository, ActivityLog activity, EvidenceRepositoryPort evidenceRepository, WorkspaceEvents events) {
        this.stories = stories;
        this.storyRepository = storyRepository;
        this.activity = activity;
        this.evidenceRepository = evidenceRepository;
        this.events = events;
    }

    @Override
    public UserStory execute(UpdateStoryCommand command) {
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            UserStory story = stories.require(command.userId(), command.workspaceId(), command.key(), Permission.EDIT_STORIES);

            if (!Objects.equals(command.version(), story.getVersion())) {
                throw new StoryVersionConflictException(story, List.of());
            }

            try {
                return apply(command, story);
            } catch (StoryChangedException lostTheRace) {
                // someone saved between the read and the write: read again and check against what is stored now
            }
        }

        throw new StoryVersionConflictException(
                stories.require(command.userId(), command.workspaceId(), command.key(), Permission.EDIT_STORIES), List.of());
    }

    private UserStory apply(UpdateStoryCommand command, UserStory story) {
        Snapshot before = Snapshot.of(story);

        story.update(
                command.title().strip(),
                Checklists.text(command.description()),
                command.priority() == null ? StoryPriority.MEDIUM : command.priority(),
                command.storyPoints(),
                Checklists.labels(command.labels()),
                Checklists.items(command.acceptanceCriteria(), story.getAcceptanceCriteria())
        );

        UserStory saved = storyRepository.save(story);
        List<String> changed = before.changedFields(saved);

        if (!changed.isEmpty()) {
            activity.record(saved.getWorkspaceId(), saved.getId(), Actor.user(command.userId()), ActivityType.STORY_UPDATED,
                    null, String.join(",", changed));
        }

        if (changed.contains("criteria")) {
            evidenceRepository.unlinkCriteriaNotIn(saved.getId(), saved.getAcceptanceCriteria().stream().map(ChecklistItem::id).toList());
        }

        if (!Objects.equals(before.points(), saved.getStoryPoints())) {
            activity.record(saved.getWorkspaceId(), saved.getId(), Actor.user(command.userId()), ActivityType.STORY_POINTS_CHANGED,
                    pointsText(before.points()), pointsText(saved.getStoryPoints()));
        }

        List<String> fields = new ArrayList<>(changed);
        if (!Objects.equals(before.points(), saved.getStoryPoints())) {
            fields.add("points");
        }
        events.batch(saved.getWorkspaceId(), Actor.user(command.userId())).storyUpdated(saved, fields).publish();

        return saved;
    }

    /** The points as shown in the history; null means the story has no estimate. */
    private static String pointsText(Integer points) {
        return points == null ? null : String.valueOf(points);
    }

    /** The editable fields before the update, to tell which ones it changed. */
    private record Snapshot(String title, String description, StoryPriority priority, Integer points, Object labels, Object criteria) {

        static Snapshot of(UserStory story) {
            return new Snapshot(story.getTitle(), story.getDescription(), story.getPriority(), story.getStoryPoints(),
                    story.getLabels(), story.getAcceptanceCriteria());
        }

        List<String> changedFields(UserStory after) {
            List<String> changed = new ArrayList<>();

            if (!Objects.equals(title, after.getTitle())) changed.add("title");
            if (!Objects.equals(description, after.getDescription())) changed.add("description");
            if (!Objects.equals(priority, after.getPriority())) changed.add("priority");
            if (!Objects.equals(labels, after.getLabels())) changed.add("labels");
            if (!Objects.equals(criteria, after.getAcceptanceCriteria())) changed.add("criteria");

            return changed;
        }
    }
}
