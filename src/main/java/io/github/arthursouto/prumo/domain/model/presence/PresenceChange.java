package io.github.arthursouto.prumo.domain.model.presence;

/** What a presence event changed for the other members. */
public enum PresenceChange {
    /** The person was not online and now is. */
    JOINED,
    /** The person is still online, but the stories they have open changed. */
    VIEWING,
    /** The person is still online, but the fields they are typing in changed. */
    EDITING,
    /** Both the stories they have open and the fields they are typing in changed. */
    VIEWING_AND_EDITING,
    /** The person's last tab is gone. */
    LEFT,
    /** Nothing the others see changed. */
    NONE,
    /** The person is not online yet and must join with their name and photo. */
    UNKNOWN
}
