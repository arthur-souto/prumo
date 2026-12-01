package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.SubtaskRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceEventPort;
import io.github.arthursouto.prumo.application.port.out.realtime.EventPosition;
import io.github.arthursouto.prumo.application.port.out.realtime.LatePayload;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeStream;
import io.github.arthursouto.prumo.application.port.out.realtime.WorkspaceEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import static org.mockito.Mockito.mock;

/** Live board events for use case tests: {@link #silent()} for tests about something else, a recorder for the rest. */
final class TestEvents implements WorkspaceEventPort {

    /** Each call to {@link #publish}, in order. */
    final List<List<WorkspaceEvent>> batches = new ArrayList<>();
    final List<UUID> workspaces = new ArrayList<>();

    static WorkspaceEvents silent() {
        return new WorkspaceEvents(new TestEvents(), mock(StoryRepositoryPort.class), mock(SubtaskRepositoryPort.class));
    }

    WorkspaceEvents using(StoryRepositoryPort storyRepository, SubtaskRepositoryPort subtaskRepository) {
        return new WorkspaceEvents(this, storyRepository, subtaskRepository);
    }

    @Override
    public synchronized void publish(UUID workspaceId, List<WorkspaceEvent> events) {
        workspaces.add(workspaceId);
        // what the log builds under its lock, built here, so the tests read plain payloads
        batches.add(events.stream()
                .map(event -> event.payload() instanceof LatePayload late
                        ? new WorkspaceEvent(event.type(), event.actor(), late.resolve(), event.compact()) : event)
                .toList());
    }

    /** The position each stream joined from, in order. */
    final List<Optional<EventPosition>> joins = new ArrayList<>();

    @Override
    public EventPosition position(UUID workspaceId) {
        return new EventPosition("test", 0);
    }

    @Override
    public synchronized RealtimeStream join(UUID workspaceId, EventPosition resumeFrom, Supplier<RealtimeStream> open) {
        joins.add(Optional.ofNullable(resumeFrom));
        return open.get();
    }

    /** Every event published, in order. */
    synchronized List<WorkspaceEvent> all() {
        return batches.stream().flatMap(List::stream).toList();
    }

    List<String> types() {
        return all().stream().map(WorkspaceEvent::type).toList();
    }
}
