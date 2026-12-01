package io.github.arthursouto.prumo.domain.model.presence;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class WorkspacePresenceTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final Duration GRACE = Duration.ofSeconds(5);
    private static final int MAX_SESSIONS = 3;
    private static final int MAX_PEOPLE = 50;

    private final Instant start = Instant.parse("2026-12-01T12:00:00Z");
    private final PresentMember ana = new PresentMember(UUID.randomUUID(), "Ana", "/api/v1/avatars/a");
    private final PresentMember bruno = new PresentMember(UUID.randomUUID(), "bruno", null);
    private final WorkspacePresence presence = new WorkspacePresence();

    private PresenceChange join(PresentMember member, UUID tab, String story, Instant at) {
        return presence.join(member, tab, story, at, MAX_SESSIONS, MAX_PEOPLE);
    }

    @Test
    void someoneNotOnlineMustJoinWithTheirNameAndPhoto() {
        assertThat(presence.heartbeat(ana.userId(), UUID.randomUUID(), null, start, MAX_SESSIONS)).isEqualTo(PresenceChange.UNKNOWN);
        assertThat(presence.isEmpty()).isTrue();

        assertThat(join(ana, UUID.randomUUID(), "PRU-1", start)).isEqualTo(PresenceChange.JOINED);
        assertThat(presence.of(ana.userId())).contains(new Presence(ana, List.of("PRU-1")));
    }

    @Test
    void severalTabsAreOnePersonViewingTheUnionOfTheirStories() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        join(ana, first, "PRU-2", start);

        assertThat(presence.heartbeat(ana.userId(), second, "PRU-1", start, MAX_SESSIONS)).isEqualTo(PresenceChange.VIEWING);
        assertThat(presence.heartbeat(ana.userId(), second, "PRU-2", start, MAX_SESSIONS)).isEqualTo(PresenceChange.VIEWING);
        assertThat(presence.heartbeat(ana.userId(), second, "PRU-2", start, MAX_SESSIONS)).isEqualTo(PresenceChange.NONE);
        assertThat(join(ana, first, "PRU-2", start)).isEqualTo(PresenceChange.NONE);

        assertThat(presence.of(ana.userId()).orElseThrow().viewing()).containsExactly("PRU-2");
        assertThat(presence.others(bruno.userId())).hasSize(1);
    }

    @Test
    void typingInAFieldIsShownForTheOpenStoryAndChangesWhatTheOthersSee() {
        UUID tab = UUID.randomUUID();
        join(ana, tab, "PRU-1", start);

        assertThat(presence.heartbeat(ana.userId(), tab, "PRU-1", "description", start, MAX_SESSIONS)).isEqualTo(PresenceChange.EDITING);
        assertThat(presence.heartbeat(ana.userId(), tab, "PRU-1", "description", start, MAX_SESSIONS)).isEqualTo(PresenceChange.NONE);
        assertThat(presence.of(ana.userId()).orElseThrow().editing()).containsExactly(new Presence.Editing("PRU-1", "description"));

        // another story and another field at once: both changed
        assertThat(presence.heartbeat(ana.userId(), tab, "PRU-2", "title", start, MAX_SESSIONS)).isEqualTo(PresenceChange.VIEWING_AND_EDITING);
        // stopping typing is a change too
        assertThat(presence.heartbeat(ana.userId(), tab, "PRU-2", null, start, MAX_SESSIONS)).isEqualTo(PresenceChange.EDITING);
        assertThat(presence.of(ana.userId()).orElseThrow().editing()).isEmpty();
    }

    @Test
    void typingWithoutAnOpenStoryCountsForNothingAndTabsAreMergedWithoutRepeats() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        join(ana, first, null, start);

        assertThat(presence.heartbeat(ana.userId(), first, null, "title", start, MAX_SESSIONS)).isEqualTo(PresenceChange.NONE);

        presence.heartbeat(ana.userId(), first, "PRU-1", "title", start, MAX_SESSIONS);
        presence.heartbeat(ana.userId(), second, "PRU-1", "title", start, MAX_SESSIONS);
        presence.heartbeat(ana.userId(), UUID.randomUUID(), "PRU-1", "description", start, MAX_SESSIONS);

        assertThat(presence.of(ana.userId()).orElseThrow().editing())
                .containsExactly(new Presence.Editing("PRU-1", "description"), new Presence.Editing("PRU-1", "title"));
    }

    @Test
    void aTabThatExpiresTakesItsTypingWithIt() {
        UUID typing = UUID.randomUUID();
        join(ana, UUID.randomUUID(), "PRU-1", start);
        presence.heartbeat(ana.userId(), typing, "PRU-1", "title", start.plusSeconds(20), MAX_SESSIONS);

        assertThat(presence.expire(start.plusSeconds(40), TIMEOUT, GRACE)).isEmpty();
        assertThat(presence.expire(start.plusSeconds(60), TIMEOUT, GRACE)).containsEntry(ana.userId(), PresenceChange.LEFT);
    }

    @Test
    void nobodySeesThemselvesAndOthersAreSortedByName() {
        join(bruno, UUID.randomUUID(), null, start);
        join(ana, UUID.randomUUID(), null, start);
        PresentMember carla = new PresentMember(UUID.randomUUID(), "Carla", null);
        join(carla, UUID.randomUUID(), null, start);

        assertThat(presence.others(carla.userId())).extracting(Presence::member).containsExactly(ana, bruno);
    }

    @Test
    void aTabWithoutHeartbeatsForTheTimeoutGoesAndThePersonWithTheirLastTab() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        join(ana, first, "PRU-1", start);
        presence.heartbeat(ana.userId(), second, "PRU-2", start.plusSeconds(20), MAX_SESSIONS);

        assertThat(presence.expire(start.plusSeconds(29), TIMEOUT, GRACE)).isEmpty();
        assertThat(presence.expire(start.plusSeconds(30), TIMEOUT, GRACE)).isEqualTo(Map.of(ana.userId(), PresenceChange.VIEWING));
        assertThat(presence.of(ana.userId()).orElseThrow().viewing()).containsExactly("PRU-2");
        assertThat(presence.expire(start.plusSeconds(50), TIMEOUT, GRACE)).isEqualTo(Map.of(ana.userId(), PresenceChange.LEFT));
        assertThat(presence.isEmpty()).isTrue();
    }

    @Test
    void aDisconnectedTabGoesAfterTheGraceUnlessItReconnectsOrBeats() {
        UUID tab = UUID.randomUUID();
        join(ana, tab, null, start);
        presence.disconnect(ana.userId(), tab, start.plusSeconds(1));

        assertThat(presence.expire(start.plusSeconds(5), TIMEOUT, GRACE)).isEmpty();
        presence.reconnect(ana.userId(), tab);
        assertThat(presence.expire(start.plusSeconds(10), TIMEOUT, GRACE)).isEmpty();

        presence.disconnect(ana.userId(), tab, start.plusSeconds(11));
        presence.heartbeat(ana.userId(), tab, null, start.plusSeconds(12), MAX_SESSIONS);
        assertThat(presence.expire(start.plusSeconds(20), TIMEOUT, GRACE)).isEmpty();

        presence.disconnect(ana.userId(), tab, start.plusSeconds(21));
        assertThat(presence.expire(start.plusSeconds(26), TIMEOUT, GRACE)).isEqualTo(Map.of(ana.userId(), PresenceChange.LEFT));
    }

    @Test
    void removingTakesEveryTabAtOnce() {
        join(ana, UUID.randomUUID(), null, start);
        join(ana, UUID.randomUUID(), null, start);

        assertThat(presence.remove(ana.userId())).isTrue();
        assertThat(presence.remove(ana.userId())).isFalse();
        assertThat(presence.isEmpty()).isTrue();
    }

    @Test
    void pastTheLimitOfTabsTheOldestIsDropped() {
        UUID oldest = UUID.randomUUID();
        join(ana, oldest, "PRU-1", start);
        presence.heartbeat(ana.userId(), UUID.randomUUID(), "PRU-2", start, MAX_SESSIONS);
        presence.heartbeat(ana.userId(), UUID.randomUUID(), "PRU-3", start, MAX_SESSIONS);

        assertThat(presence.heartbeat(ana.userId(), UUID.randomUUID(), "PRU-4", start, MAX_SESSIONS)).isEqualTo(PresenceChange.VIEWING);

        assertThat(presence.of(ana.userId()).orElseThrow().viewing()).containsExactly("PRU-2", "PRU-3", "PRU-4");
    }

    @Test
    void pastTheLimitOfPeopleNewcomersAreNotShown() {
        join(ana, UUID.randomUUID(), null, start);

        assertThat(presence.join(bruno, UUID.randomUUID(), null, start, MAX_SESSIONS, 1)).isEqualTo(PresenceChange.NONE);
        assertThat(presence.of(bruno.userId())).isEmpty();
    }

    @Test
    void disconnectingOrReconnectingAnUnknownTabChangesNothing() {
        presence.disconnect(ana.userId(), UUID.randomUUID(), start);
        presence.reconnect(ana.userId(), UUID.randomUUID());

        assertThat(presence.isEmpty()).isTrue();
    }
}
