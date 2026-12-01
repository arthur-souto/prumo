package io.github.arthursouto.prumo.application.port.out.realtime;

/**
 * One message on a workspace's real-time channel, sent to the browser as {@code {"type": "...", "payload": {...}}}.
 * The payload is a plain record the adapter serializes to JSON; it carries only what every member of the workspace may
 * see (never an e-mail or a role).
 *
 * @param type    what happened, namespaced by feature ({@code presence.snapshot}, {@code presence.joined}, ...)
 * @param payload the data of the message
 */
public record RealtimeMessage(String type, Object payload) {

    /** The full state of the room, sent first on every connect and reconnect; the client replaces what it had. */
    public static final String PRESENCE_SNAPSHOT = "presence.snapshot";
    /** Someone came online in the workspace. */
    public static final String PRESENCE_JOINED = "presence.joined";
    /** Someone went offline: their last tab closed, lost its connection or they left the workspace. */
    public static final String PRESENCE_LEFT = "presence.left";
    /** The stories someone has open changed. */
    public static final String PRESENCE_VIEWING = "presence.viewing";
    /** The fields someone is typing in changed (a story's title or description). */
    public static final String PRESENCE_EDITING = "presence.editing";
}
