package io.github.arthursouto.prumo.domain.model.presence;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Who is online in one workspace (Cowork). Each browser tab is a session that says it is still open with a heartbeat;
 * the sessions of a person are grouped, so several tabs show as one person, and what they are viewing is the union of
 * the stories open in their tabs.
 *
 * <p>A session goes away when it misses heartbeats for the presence timeout, or a short grace after its stream closed
 * (so a reconnect does not make the person blink), or at once when the person leaves the workspace. A person goes away
 * with their last session.</p>
 *
 * <p>Not thread-safe: the registry that holds it serializes the changes of each workspace.</p>
 */
public class WorkspacePresence {

    private final Map<UUID, Person> people = new LinkedHashMap<>();

    private static final class Person {
        private final PresentMember member;
        private final Map<UUID, Session> sessions = new LinkedHashMap<>();

        private Person(PresentMember member) {
            this.member = member;
        }

        private List<String> viewing() {
            return sessions.values().stream()
                    .map(Session::storyKey)
                    .filter(Objects::nonNull)
                    .distinct()
                    .sorted()
                    .toList();
        }

        /** The fields being typed in, in a story the tab has open; a tab says what it types in only for its open story. */
        private List<Presence.Editing> editing() {
            return sessions.values().stream()
                    .filter(session -> session.storyKey() != null && session.editing() != null)
                    .map(session -> new Presence.Editing(session.storyKey(), session.editing()))
                    .distinct()
                    .sorted(Comparator.comparing(Presence.Editing::storyKey).thenComparing(Presence.Editing::field))
                    .toList();
        }

        private Presence presence() {
            return new Presence(member, viewing(), editing());
        }

        /** What changed for the others between a past state and now. */
        private PresenceChange changeFrom(List<String> viewingBefore, List<Presence.Editing> editingBefore) {
            boolean viewingChanged = !viewingBefore.equals(viewing());
            boolean editingChanged = !editingBefore.equals(editing());

            if (viewingChanged && editingChanged) return PresenceChange.VIEWING_AND_EDITING;
            if (viewingChanged) return PresenceChange.VIEWING;
            return editingChanged ? PresenceChange.EDITING : PresenceChange.NONE;
        }
    }

    private record Session(String storyKey, String editing, Instant lastSeen, Instant disconnectedAt) {
    }

    /**
     * A heartbeat of someone already online: refreshes the session (or adds it, for a new tab) and what it is viewing.
     *
     * @return {@link PresenceChange#UNKNOWN} if the person is not online yet (call {@link #join}),
     * {@link PresenceChange#VIEWING} if what they view changed, or {@link PresenceChange#NONE}
     */
    public PresenceChange heartbeat(UUID userId, UUID sessionId, String storyKey, Instant now, int maxSessionsPerUser) {
        return heartbeat(userId, sessionId, storyKey, null, now, maxSessionsPerUser);
    }

    /**
     * Same, saying which field of the open story the tab is typing in ({@code editing}, null when none). It only counts
     * with an open story.
     *
     * @return {@link PresenceChange#UNKNOWN} if the person is not online yet (call {@link #join}), or what changed for
     * the others: the stories open, the fields typed in, both or neither
     */
    public PresenceChange heartbeat(UUID userId, UUID sessionId, String storyKey, String editing, Instant now, int maxSessionsPerUser) {
        Person person = people.get(userId);
        if (person == null) {
            return PresenceChange.UNKNOWN;
        }

        List<String> viewingBefore = person.viewing();
        List<Presence.Editing> editingBefore = person.editing();
        person.sessions.remove(sessionId);
        person.sessions.put(sessionId, new Session(storyKey, editing, now, null));
        while (person.sessions.size() > maxSessionsPerUser) {
            person.sessions.remove(person.sessions.keySet().iterator().next());
        }
        return person.changeFrom(viewingBefore, editingBefore);
    }

    /**
     * The first heartbeat of someone not online yet. When the workspace already has {@code maxPeople} online, the
     * person is not added ({@link PresenceChange#NONE}). If they came online meanwhile, it is a plain heartbeat.
     */
    public PresenceChange join(PresentMember member, UUID sessionId, String storyKey, Instant now, int maxSessionsPerUser, int maxPeople) {
        return join(member, sessionId, storyKey, null, now, maxSessionsPerUser, maxPeople);
    }

    public PresenceChange join(PresentMember member, UUID sessionId, String storyKey, String editing, Instant now, int maxSessionsPerUser, int maxPeople) {
        if (people.containsKey(member.userId())) {
            return heartbeat(member.userId(), sessionId, storyKey, editing, now, maxSessionsPerUser);
        }
        if (people.size() >= maxPeople) {
            return PresenceChange.NONE;
        }

        Person person = new Person(member);
        person.sessions.put(sessionId, new Session(storyKey, editing, now, null));
        people.put(member.userId(), person);
        return PresenceChange.JOINED;
    }

    /** The tab's stream closed: the session stays for the disconnect grace, unless a heartbeat or reconnect comes first. */
    public void disconnect(UUID userId, UUID sessionId, Instant now) {
        Optional.ofNullable(people.get(userId))
                .ifPresent(person -> person.sessions.computeIfPresent(sessionId,
                        (id, session) -> new Session(session.storyKey(), session.editing(), session.lastSeen(), now)));
    }

    /** The tab's stream is open again: the session no longer counts as disconnected. */
    public void reconnect(UUID userId, UUID sessionId) {
        Optional.ofNullable(people.get(userId))
                .ifPresent(person -> person.sessions.computeIfPresent(sessionId,
                        (id, session) -> new Session(session.storyKey(), session.editing(), session.lastSeen(), null)));
    }

    /**
     * Removes the sessions that missed heartbeats for {@code timeout}, and those disconnected for {@code grace}.
     *
     * @return each person whose presence changed: {@link PresenceChange#LEFT}, or what changed for someone still online
     */
    public Map<UUID, PresenceChange> expire(Instant now, Duration timeout, Duration grace) {
        Map<UUID, PresenceChange> changes = new LinkedHashMap<>();
        for (var iterator = people.values().iterator(); iterator.hasNext(); ) {
            Person person = iterator.next();
            List<String> viewingBefore = person.viewing();
            List<Presence.Editing> editingBefore = person.editing();
            person.sessions.values().removeIf(session -> !session.lastSeen().plus(timeout).isAfter(now)
                    || session.disconnectedAt() != null && !session.disconnectedAt().plus(grace).isAfter(now));

            if (person.sessions.isEmpty()) {
                iterator.remove();
                changes.put(person.member.userId(), PresenceChange.LEFT);
            } else {
                PresenceChange change = person.changeFrom(viewingBefore, editingBefore);
                if (change != PresenceChange.NONE) {
                    changes.put(person.member.userId(), change);
                }
            }
        }
        return changes;
    }

    /** Takes someone offline at once, all tabs: they left the workspace or were removed. Whether they were online. */
    public boolean remove(UUID userId) {
        return people.remove(userId) != null;
    }

    /** The person's presence, if online. */
    public Optional<Presence> of(UUID userId) {
        return Optional.ofNullable(people.get(userId)).map(Person::presence);
    }

    /** Everyone online except {@code userId}: nobody sees themselves. Sorted by name. */
    public List<Presence> others(UUID userId) {
        List<Presence> others = new ArrayList<>();
        people.forEach((id, person) -> {
            if (!id.equals(userId)) {
                others.add(person.presence());
            }
        });
        others.sort(Comparator.comparing((Presence presence) -> String.valueOf(presence.member().name()), String.CASE_INSENSITIVE_ORDER));
        return others;
    }

    public boolean isEmpty() {
        return people.isEmpty();
    }
}
