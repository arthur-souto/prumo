package io.github.arthursouto.prumo.domain.model.presence;

import java.util.List;

/**
 * Someone online in a workspace and the stories they have open, across all their tabs.
 *
 * @param viewing the keys of the stories open in any of the person's tabs, sorted, without repeats
 */
public record Presence(PresentMember member, List<String> viewing) {
}
