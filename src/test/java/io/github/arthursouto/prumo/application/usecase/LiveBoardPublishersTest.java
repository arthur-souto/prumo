package io.github.arthursouto.prumo.application.usecase;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import io.github.arthursouto.prumo.application.port.out.CommentRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.SubtaskRepositoryPort;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Keeps the live board complete: every class of the application that writes stories, subtasks or comments must either
 * publish through {@link WorkspaceEvents} or be listed below as a deliberate exception, with the reason. A new use case
 * that writes and forgets to publish fails here instead of leaving other members' boards stale.
 */
class LiveBoardPublishersTest {

    private static final Set<Class<?>> WRITE_PORTS = Set.of(StoryRepositoryPort.class, SubtaskRepositoryPort.class, CommentRepositoryPort.class);
    private static final Set<String> WRITE_METHODS = Set.of("save", "saveAll", "deleteById", "delete", "savePullRequest");

    /** The classes that publish what they change. */
    private static final Set<Class<?>> PUBLISHERS = Set.of(
            CreateStoryService.class, UpdateStoryService.class, MoveStoryService.class, DeleteStoryService.class,
            AssignStoryService.class, PlanStoryService.class, LinkStoryRepositoryService.class, CreateStoryRepositoryService.class,
            SetChecklistItemDoneService.class,
            CreateSubtaskService.class, UpdateSubtaskService.class, ChangeSubtaskStatusService.class, DeleteSubtaskService.class,
            CreateSubtaskBranchService.class, SubtaskWorkflow.class, PullRequestSyncer.class,
            AddCommentService.class, EditCommentService.class, DeleteCommentService.class,
            CreateColumnService.class, RenameColumnService.class, ReorderColumnsService.class, DeleteColumnService.class,
            UpdateBoardSettingsService.class, StartSprintService.class, CloseSprintService.class, DeleteSprintService.class,
            // unassigns the stories of whoever leaves, through WorkspaceRepositoryPort.removeMember
            MemberDeparture.class
    );

    /** Classes that write through those ports and do not publish, and why. None today. */
    private static final Map<Class<?>, String> EXCEPTIONS = Map.of();

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("io.github.arthursouto.prumo.application.usecase");

    @Test
    void everyClassThatWritesStoriesSubtasksOrCommentsPublishesOrIsAnException() {
        Set<String> writers = new TreeSet<>();
        Set<String> unlisted = new TreeSet<>();

        for (JavaClass javaClass : CLASSES) {
            Class<?> type = topLevel(javaClass).reflect();
            if (writes(javaClass)) {
                writers.add(type.getSimpleName());
                if (!PUBLISHERS.contains(type) && !EXCEPTIONS.containsKey(type)) {
                    unlisted.add(type.getSimpleName());
                }
            }
        }

        // the detection itself works: these write through each of the three ports
        assertThat(writers).contains("MoveStoryService", "DeleteSubtaskService", "DeleteCommentService", "PullRequestSyncer");

        assertThat(unlisted)
                .as("these write through StoryRepositoryPort, SubtaskRepositoryPort or CommentRepositoryPort without publishing "
                        + "to the live board: publish with WorkspaceEvents as the last statement, or add them to EXCEPTIONS with the reason")
                .isEmpty();
    }

    @Test
    void everyPublisherReallyPublishes() {
        Set<String> silent = new TreeSet<>();

        for (Class<?> publisher : PUBLISHERS) {
            JavaClass javaClass = CLASSES.get(publisher);
            boolean publishes = javaClass.getMethodCallsFromSelf().stream()
                    .anyMatch(call -> call.getTargetOwner().getName().startsWith(WorkspaceEvents.class.getName()));
            if (!publishes) {
                silent.add(publisher.getSimpleName());
            }
        }

        assertThat(silent).as("listed as publishers but never call WorkspaceEvents").isEmpty();
        assertThat(EXCEPTIONS.keySet()).doesNotContainAnyElementsOf(PUBLISHERS);
    }

    private static boolean writes(JavaClass javaClass) {
        return javaClass.getMethodCallsFromSelf().stream().anyMatch(LiveBoardPublishersTest::isWrite);
    }

    private static boolean isWrite(JavaMethodCall call) {
        return WRITE_METHODS.contains(call.getName())
                && WRITE_PORTS.stream().anyMatch(port -> call.getTargetOwner().isEquivalentTo(port));
    }

    private static JavaClass topLevel(JavaClass javaClass) {
        JavaClass current = javaClass;
        while (current.getEnclosingClass().isPresent()) {
            current = current.getEnclosingClass().get();
        }
        return current;
    }
}
