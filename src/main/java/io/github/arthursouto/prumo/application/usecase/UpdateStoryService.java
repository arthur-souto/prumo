package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.exceptions.StoryVersionConflictException;
import io.github.arthursouto.prumo.application.port.in.UpdateStoryUseCase;
import io.github.arthursouto.prumo.application.port.in.command.UpdateStoryCommand;
import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.StoryChangedException;
import io.github.arthursouto.prumo.domain.model.activity.ActivityType;
import io.github.arthursouto.prumo.domain.model.story.ChecklistItem;
import io.github.arthursouto.prumo.domain.model.story.StoryFields;
import io.github.arthursouto.prumo.domain.model.story.StoryMerge;
import io.github.arthursouto.prumo.domain.model.story.StoryPriority;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Edits a story's fields. The edit says which version of the story it started from.
 *
 * <ul>
 *   <li>Still the current version: the edit replaces the fields, as sent.</li>
 *   <li>An older version, and the edit says the values it started from ({@code base}): it is merged by field with what
 *       others changed since ({@link StoryMerge}). Fields that only one side changed are kept; if both changed the same
 *       field differently the edit is refused with the list of those fields and nothing is written.</li>
 *   <li>An older version without {@code base}: refused, with the story as it is now.</li>
 * </ul>
 *
 * <p>Losing a race at the moment of saving (someone saved between the read and the write) starts over from a fresh
 * read, up to {@link #MAX_ATTEMPTS} times; the merge is computed again against what is stored by then. The history and
 * the live event only list the fields the edit really changed, so a merge that adds nothing writes and publishes
 * nothing.</p>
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

            try {
                if (Objects.equals(command.version(), story.getVersion())) {
                    return apply(command, story, mine(command, story.getAcceptanceCriteria()));
                }

                return merged(command, story);
            } catch (StoryChangedException lostTheRace) {
                // someone saved between the read and the write: read again and decide against what is stored now
            }
        }

        throw new StoryVersionConflictException(
                stories.require(command.userId(), command.workspaceId(), command.key(), Permission.EDIT_STORIES), List.of());
    }

    /** An edit from an outdated version: merged when it brought its base, refused otherwise. */
    private UserStory merged(UpdateStoryCommand command, UserStory story) {
        if (command.base() == null) {
            throw new StoryVersionConflictException(story, List.of());
        }

        StoryFields theirs = StoryFields.of(story);
        StoryFields base = fields(command.base().title(), command.base().description(), command.base().priority(),
                command.base().storyPoints(), command.base().labels(), Checklists.itemsKeepingIds(command.base().acceptanceCriteria()));
        // an item the editor kept keeps its id when either the stored story or the base knows it
        List<ChecklistItem> known = new ArrayList<>(theirs.criteria());
        known.addAll(base.criteria());
        StoryMerge.Result result = StoryMerge.merge(base, theirs, mine(command, known));

        if (!result.clean()) {
            throw new StoryVersionConflictException(story, result.conflicts());
        }
        if (result.fields().equals(theirs)) {
            return story;
        }

        return apply(command, story, result.fields());
    }

    private static StoryFields mine(UpdateStoryCommand command, List<ChecklistItem> known) {
        return fields(command.title(), command.description(), command.priority(), command.storyPoints(), command.labels(),
                Checklists.items(command.acceptanceCriteria(), known));
    }

    private static StoryFields fields(String title, String description, StoryPriority priority, Integer points,
                                      List<String> labels, List<ChecklistItem> criteria) {
        return new StoryFields(title == null ? null : title.strip(), Checklists.text(description),
                priority == null ? StoryPriority.MEDIUM : priority, points, Checklists.labels(labels), criteria);
    }

    private UserStory apply(UpdateStoryCommand command, UserStory story, StoryFields fields) {
        Snapshot before = Snapshot.of(story);

        story.update(fields.title(), fields.description(), fields.priority(), fields.points(), fields.labels(), fields.criteria());

        UserStory saved = storyRepository.save(story);
        List<String> changed = before.changedFields(saved);
        Actor actor = Actor.of(command.source(), command.userId());

        // a new title has its own entry, with the old and the new one, as the points do; the others only name the fields
        List<String> edited = changed.stream().filter(field -> !field.equals("title")).toList();

        if (!edited.isEmpty()) {
            activity.record(saved.getWorkspaceId(), saved.getId(), actor, ActivityType.STORY_UPDATED,
                    null, String.join(",", edited));
        }

        if (changed.contains("title")) {
            activity.record(saved.getWorkspaceId(), saved.getId(), actor, ActivityType.STORY_RENAMED,
                    before.title(), saved.getTitle());
        }

        if (changed.contains("criteria")) {
            evidenceRepository.unlinkCriteriaNotIn(saved.getId(), saved.getAcceptanceCriteria().stream().map(ChecklistItem::id).toList());
        }

        if (!Objects.equals(before.points(), saved.getStoryPoints())) {
            activity.record(saved.getWorkspaceId(), saved.getId(), actor, ActivityType.STORY_POINTS_CHANGED,
                    pointsText(before.points()), pointsText(saved.getStoryPoints()));
        }

        List<String> applied = new ArrayList<>(changed);
        if (!Objects.equals(before.points(), saved.getStoryPoints())) {
            applied.add("points");
        }
        events.batch(saved.getWorkspaceId(), actor).storyUpdated(saved, applied).publish();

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
