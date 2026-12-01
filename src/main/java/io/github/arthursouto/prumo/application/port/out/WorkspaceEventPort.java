package io.github.arthursouto.prumo.application.port.out;

import io.github.arthursouto.prumo.application.port.out.realtime.EventPosition;
import io.github.arthursouto.prumo.application.port.out.realtime.WorkspaceEvent;

import java.util.List;
import java.util.UUID;

/**
 * The live board's event log: every change to a workspace's stories, subtasks, comments or board, numbered and handed
 * to the workspace's open real-time streams in that order.
 *
 * <p>Each workspace has a monotonic version. {@link #publish} gives the events consecutive versions and delivers them
 * in version order, as one step: two concurrent publishes never interleave, and a stream never sees version
 * {@code n + 1} before {@code n}. Delivery does not wait for slow clients; a stream that falls too far behind is
 * closed, and its browser reconnects and resynchronises.</p>
 *
 * <p>A version only means something within an {@link EventPosition#epoch() epoch}: the log is kept in memory, so a
 * restart starts a new epoch and the clients reload the board. See docs/cowork.md.</p>
 */
public interface WorkspaceEventPort {

    /** Numbers the events (in the given order), keeps them in the workspace's log and sends them to its streams. */
    void publish(UUID workspaceId, List<WorkspaceEvent> events);

    /** The epoch and the version of the last event published in the workspace (0 when none was). */
    EventPosition position(UUID workspaceId);
}
