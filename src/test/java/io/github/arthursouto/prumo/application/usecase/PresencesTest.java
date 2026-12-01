package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.command.DisconnectPresenceSessionCommand;
import io.github.arthursouto.prumo.application.port.in.command.SendPresenceHeartbeatCommand;
import io.github.arthursouto.prumo.application.port.out.PresenceRegistryPort;
import io.github.arthursouto.prumo.application.port.out.RealtimePublisherPort;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.realtime.PresencePayloads;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeMessage;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.presence.WorkspacePresence;
import io.github.arthursouto.prumo.domain.model.user.Role;
import io.github.arthursouto.prumo.domain.model.user.User;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The presence use cases with a real {@link WorkspacePresence} in a simple map registry, the publisher and the user
 * lookup mocked, and a clock the test moves.
 */
@ExtendWith(MockitoExtension.class)
class PresencesTest {

    @Mock
    private RealtimePublisherPort publisher;

    @Mock
    private UserRepositoryPort userRepository;

    @Mock
    private WorkspaceRepositoryPort workspaceRepository;

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-01T12:00:00Z"));
    private final MapRegistry registry = new MapRegistry();
    private Presences presences;
    private SendPresenceHeartbeatService heartbeat;
    private Workspace workspace;
    private UUID anaId;
    private UUID brunoId;

    @BeforeEach
    void setUp() {
        anaId = UUID.randomUUID();
        brunoId = UUID.randomUUID();
        workspace = Workspace.create("Acme", "acme", null, anaId);
        workspace.addMember(brunoId, WorkspaceRole.VIEWER, Instant.EPOCH);
        lenient().when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));
        lenient().when(userRepository.findById(anaId)).thenReturn(Optional.of(user(anaId, "Ana")));
        lenient().when(userRepository.findById(brunoId)).thenReturn(Optional.of(user(brunoId, "Bruno")));
        presences = new Presences(registry, publisher, userRepository, clock,
                new Presences.Settings(Duration.ofSeconds(30), Duration.ofSeconds(5), 10, 500));
        heartbeat = new SendPresenceHeartbeatService(new WorkspaceAccess(workspaceRepository), registry, presences);
    }

    private static User user(UUID id, String name) {
        return User.restore(id, name, name.toLowerCase() + "@example.com", null, Role.USER, "/api/v1/avatars/" + id, true,
                Instant.EPOCH, Instant.EPOCH);
    }

    private void beat(UUID userId, UUID tab, String story) {
        heartbeat.execute(new SendPresenceHeartbeatCommand(userId, workspace.getId(), tab, story));
    }

    @Test
    void theFirstHeartbeatTellsTheOthersSomeoneJoinedAndReadsTheNameOnce() {
        UUID tab = UUID.randomUUID();

        beat(anaId, tab, "PRU-1");
        beat(anaId, tab, "PRU-1");

        verify(publisher).broadcastExcept(workspace.getId(), anaId,
                new RealtimeMessage(RealtimeMessage.PRESENCE_JOINED, new PresencePayloads.Member(anaId, "Ana", "/api/v1/avatars/" + anaId, List.of("PRU-1"))));
        verify(userRepository, times(1)).findById(anaId);
        verify(publisher, times(1)).broadcastExcept(any(), any(), any());
    }

    @Test
    void openingAnotherStoryTellsTheOthersWhatThePersonIsViewing() {
        UUID tab = UUID.randomUUID();
        beat(anaId, tab, null);

        beat(anaId, UUID.randomUUID(), "PRU-7");

        verify(publisher).broadcastExcept(workspace.getId(), anaId,
                new RealtimeMessage(RealtimeMessage.PRESENCE_VIEWING, new PresencePayloads.Viewing(anaId, List.of("PRU-7"))));
    }

    private List<io.github.arthursouto.prumo.domain.model.presence.Presence.Editing> editingOf(UUID userId) {
        return registry.update(workspace.getId(), presence -> presence.of(userId).orElseThrow().editing());
    }

    private void type(UUID userId, UUID tab, String story, String field) {
        heartbeat.execute(new SendPresenceHeartbeatCommand(userId, workspace.getId(), tab, story, field));
    }

    @Test
    void aMemberWhoCanEditTellsTheOthersWhichFieldIsBeingTyped() {
        UUID tab = UUID.randomUUID();
        beat(anaId, tab, "PRU-1");

        type(anaId, tab, "PRU-1", "description");
        type(anaId, tab, "PRU-1", null);

        verify(publisher).broadcastExcept(workspace.getId(), anaId, new RealtimeMessage(RealtimeMessage.PRESENCE_EDITING,
                new PresencePayloads.Editing(anaId, List.of(new PresencePayloads.EditingField("PRU-1", "description")))));
        verify(publisher).broadcastExcept(workspace.getId(), anaId, new RealtimeMessage(RealtimeMessage.PRESENCE_EDITING,
                new PresencePayloads.Editing(anaId, List.of())));
    }

    @Test
    void aViewerIsNeverShownAsTyping() {
        UUID tab = UUID.randomUUID();

        type(brunoId, tab, "PRU-1", "title");
        type(brunoId, tab, "PRU-1", "description");

        assertThat(editingOf(brunoId)).isEmpty();
        verify(publisher, times(1)).broadcastExcept(any(), any(), any());
    }

    @Test
    void typingWithoutAStoryIsIgnored() {
        UUID tab = UUID.randomUUID();

        type(anaId, tab, null, "title");

        assertThat(editingOf(anaId)).isEmpty();
    }

    @Test
    void aStrangerGets404AndIsNeverOnline() {
        UUID stranger = UUID.randomUUID();

        assertThatThrownBy(() -> beat(stranger, UUID.randomUUID(), null)).isInstanceOf(ResourceNotFoundException.class);

        assertThat(registry.workspaces()).isEmpty();
        verifyNoInteractions(publisher);
    }

    @Test
    void aHeartbeatPastTheRateLimitIsIgnoredBeforeAnyLookup() {
        registry.allowed = false;

        beat(anaId, UUID.randomUUID(), null);

        verifyNoInteractions(workspaceRepository, userRepository, publisher);
    }

    @Test
    void theSnapshotListsTheOthersOnlyAndClearsTheTabsDisconnect() {
        UUID anaTab = UUID.randomUUID();
        beat(anaId, anaTab, "PRU-1");
        beat(brunoId, UUID.randomUUID(), null);
        presences.disconnected(workspace.getId(), anaId, anaTab);

        assertThat(presences.connected(workspace.getId(), anaId, anaTab)).extracting(presence -> presence.member().name())
                .containsExactly("Bruno");

        clock.advance(Duration.ofSeconds(10));
        presences.expire();
        verify(publisher, never()).broadcastExcept(workspace.getId(), anaId, PresencePayloads.left(anaId));
    }

    @Test
    void aClosedTabLeavesAfterTheGraceAndTheOthersAreTold() {
        UUID tab = UUID.randomUUID();
        beat(anaId, tab, null);
        new DisconnectPresenceSessionService(presences).execute(new DisconnectPresenceSessionCommand(workspace.getId(), anaId, tab));

        clock.advance(Duration.ofSeconds(4));
        new ExpirePresenceService(presences).execute();
        verify(publisher, never()).broadcastExcept(workspace.getId(), anaId, PresencePayloads.left(anaId));

        clock.advance(Duration.ofSeconds(1));
        new ExpirePresenceService(presences).execute();
        verify(publisher).broadcastExcept(workspace.getId(), anaId, PresencePayloads.left(anaId));
        assertThat(registry.workspaces()).isEmpty();
    }

    @Test
    void withoutHeartbeatsThePersonLeavesAfterTheTimeout() {
        beat(anaId, UUID.randomUUID(), null);

        clock.advance(Duration.ofSeconds(29));
        presences.expire();
        verify(publisher, never()).broadcastExcept(workspace.getId(), anaId, PresencePayloads.left(anaId));

        clock.advance(Duration.ofSeconds(1));
        presences.expire();
        verify(publisher).broadcastExcept(workspace.getId(), anaId, PresencePayloads.left(anaId));
    }

    @Test
    void evictingTakesThePersonOfflineAtOnceAndClosesTheirStreams() {
        beat(brunoId, UUID.randomUUID(), null);

        presences.evict(workspace.getId(), brunoId);

        verify(publisher).broadcastExcept(workspace.getId(), brunoId, PresencePayloads.left(brunoId));
        verify(publisher).close(workspace.getId(), brunoId);
        assertThat(registry.workspaces()).isEmpty();
    }

    @Test
    void evictingSomeoneOfflineOnlyClosesTheirStreams() {
        presences.evict(workspace.getId(), brunoId);

        verify(publisher, never()).broadcastExcept(any(), any(), any());
        verify(publisher).close(workspace.getId(), brunoId);
    }

    @Test
    void anAccountDeletedMeanwhileIsNotShown() {
        when(userRepository.findById(anaId)).thenReturn(Optional.empty());

        beat(anaId, UUID.randomUUID(), null);

        verifyNoInteractions(publisher);
        assertThat(registry.workspaces()).isEmpty();
    }

    /** The port's contract on a plain map: the tests run on one thread. */
    private static final class MapRegistry implements PresenceRegistryPort {

        private final Map<UUID, WorkspacePresence> presence = new HashMap<>();
        private boolean allowed = true;

        @Override
        public <T> T update(UUID workspaceId, Function<WorkspacePresence, T> change) {
            WorkspacePresence current = presence.computeIfAbsent(workspaceId, id -> new WorkspacePresence());
            T result = change.apply(current);
            if (current.isEmpty()) {
                presence.remove(workspaceId);
            }
            return result;
        }

        @Override
        public Set<UUID> workspaces() {
            return Set.copyOf(presence.keySet());
        }

        @Override
        public boolean allowHeartbeat(UUID userId, UUID sessionId) {
            return allowed;
        }
    }

    private static final class MutableClock extends Clock {

        private Instant now;

        private MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
