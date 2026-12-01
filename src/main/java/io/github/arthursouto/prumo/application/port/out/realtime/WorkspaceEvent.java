package io.github.arthursouto.prumo.application.port.out.realtime;

/**
 * One change to publish on the live board, before it gets its version.
 *
 * @param type    what happened, one of the {@link BoardPayloads} types
 * @param actor   who did it
 * @param payload what the clients need to apply it; only what any member of the workspace can read
 * @param compact a smaller payload to send instead when {@code payload} is past the size limit (a comment's text left
 *                out, for instance), or null when there is none and the clients should reload the board
 */
public record WorkspaceEvent(String type, EventActor actor, Object payload, Object compact) {

    public WorkspaceEvent(String type, EventActor actor, Object payload) {
        this(type, actor, payload, null);
    }
}
