package io.github.arthursouto.prumo.domain.exceptions;

/**
 * A story was changed by someone else after it was read, so saving it would overwrite that change (HTTP 409, code
 * {@value #CODE}). Nothing was written. The caller reads the story again, decides what still applies and tries again
 * (editing) or lets the person know (everything else).
 */
public class StoryChangedException extends ConflictException {

    public static final String CODE = "STORY_CHANGED";

    public StoryChangedException() {
        super(CODE, "The story was changed by someone else");
    }
}
