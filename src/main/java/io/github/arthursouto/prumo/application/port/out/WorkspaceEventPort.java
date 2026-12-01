package io.github.arthursouto.prumo.application.port.out;

import io.github.arthursouto.prumo.application.port.out.realtime.EventPosition;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeStream;
import io.github.arthursouto.prumo.application.port.out.realtime.WorkspaceEvent;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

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

    /**
     * Opens a stream on the workspace's sequencer: while no event of the workspace can be published, runs
     * {@code open} (which registers the stream and sends it the presence snapshot), then sends it a
     * {@code workspace.sync} and, when the tab can catch up, the events it missed since {@code resumeFrom}. A live
     * event therefore never reaches the stream before those.
     *
     * <p>Catching up needs the same epoch, a position no newer than the log's, every missing event still kept, and no
     * more than {@code maxReplay} of them; otherwise the sync says {@code resync} and nothing is replayed, and the
     * client reloads the board. With no {@code resumeFrom}, the sync just tells the log's position.</p>
     */
    RealtimeStream join(UUID workspaceId, EventPosition resumeFrom, Supplier<RealtimeStream> open);
}
