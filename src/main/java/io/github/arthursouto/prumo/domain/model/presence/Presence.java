package io.github.arthursouto.prumo.domain.model.presence;

import java.util.List;

/**
 * Someone online in a workspace, the stories they have open and the fields they are typing in, across all their tabs.
 *
 * @param viewing the keys of the stories open in any of the person's tabs, sorted, without repeats
 * @param editing what the person is typing in right now, in any tab: a story and a field of it, sorted, without repeats
 */
public record Presence(PresentMember member, List<String> viewing, List<Editing> editing) {

    /** A field of a story that someone is typing in. */
    public record Editing(String storyKey, String field) {
    }

    public Presence(PresentMember member, List<String> viewing) {
        this(member, viewing, List.of());
    }
}
