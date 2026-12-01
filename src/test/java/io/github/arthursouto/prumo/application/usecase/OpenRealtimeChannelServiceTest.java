package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.command.OpenRealtimeChannelCommand;
import io.github.arthursouto.prumo.application.port.out.RealtimeChannelPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.realtime.EventPosition;
import io.github.arthursouto.prumo.application.port.out.realtime.PresencePayloads;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeMessage;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeStream;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.presence.Presence;
import io.github.arthursouto.prumo.domain.model.presence.PresentMember;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OpenRealtimeChannelServiceTest {

    @Mock
    private WorkspaceRepositoryPort workspaceRepository;

    @Mock
    private RealtimeChannelPort channel;

    @Mock
    private Presences presences;

    private OpenRealtimeChannelService service;
    private final TestEvents events = new TestEvents();
    private final UUID ownerId = UUID.randomUUID();
    private final Instant expiresAt = Instant.parse("2026-12-01T12:15:00Z");
    private Workspace workspace;

    @BeforeEach
    void setUp() {
        workspace = Workspace.create("Acme", "acme", null, ownerId);
        service = new OpenRealtimeChannelService(new WorkspaceAccess(workspaceRepository), channel, presences, events);
    }

    @Test
    void aMemberGetsAStreamThatStartsWithTheSnapshot() {
        UUID tab = UUID.randomUUID();
        RealtimeStream stream = new RealtimeStream(UUID.randomUUID());
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));
        when(channel.open(workspace.getId(), ownerId, tab, expiresAt)).thenReturn(stream);
        PresentMember ana = new PresentMember(UUID.randomUUID(), "Ana", null);
        when(presences.connected(workspace.getId(), ownerId, tab)).thenReturn(List.of(new Presence(ana, List.of("PRU-1"))));

        EventPosition from = new EventPosition("epoch", 7);
        RealtimeStream opened = service.execute(new OpenRealtimeChannelCommand(ownerId, workspace.getId(), tab, expiresAt, from));

        assertThat(opened).isEqualTo(stream);
        // opened, with its snapshot, on the live board's sequencer, from where the tab's board stands
        assertThat(events.joins).containsExactly(Optional.of(from));
        ArgumentCaptor<RealtimeMessage> message = ArgumentCaptor.forClass(RealtimeMessage.class);
        InOrder order = inOrder(channel, presences);
        order.verify(channel).open(workspace.getId(), ownerId, tab, expiresAt);
        order.verify(presences).connected(workspace.getId(), ownerId, tab);
        order.verify(channel).send(eq(stream), message.capture());
        assertThat(message.getValue().type()).isEqualTo(RealtimeMessage.PRESENCE_SNAPSHOT);
        assertThat(message.getValue().payload()).isEqualTo(new PresencePayloads.Snapshot(
                List.of(new PresencePayloads.Member(ana.userId(), "Ana", null, List.of("PRU-1")))));
    }

    @Test
    void aStrangerGets404AndNoStream() {
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));

        assertThatThrownBy(() -> service.execute(new OpenRealtimeChannelCommand(UUID.randomUUID(), workspace.getId(),
                UUID.randomUUID(), expiresAt)))
                .isInstanceOf(ResourceNotFoundException.class);

        verifyNoInteractions(channel, presences);
        assertThat(events.joins).isEmpty();
    }
}
