package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.command.OpenRealtimeChannelCommand;
import io.github.arthursouto.prumo.application.port.out.RealtimeChannelPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeMessage;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeStream;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OpenRealtimeChannelServiceTest {

    @Mock
    private WorkspaceRepositoryPort workspaceRepository;

    @Mock
    private RealtimeChannelPort channel;

    private OpenRealtimeChannelService service;
    private final UUID ownerId = UUID.randomUUID();
    private final Instant expiresAt = Instant.parse("2026-12-01T12:15:00Z");
    private Workspace workspace;

    @BeforeEach
    void setUp() {
        workspace = Workspace.create("Acme", "acme", null, ownerId);
        service = new OpenRealtimeChannelService(new WorkspaceAccess(workspaceRepository), channel);
    }

    @Test
    void aMemberGetsAStreamThatStartsWithTheSnapshot() {
        UUID tab = UUID.randomUUID();
        RealtimeStream stream = new RealtimeStream(UUID.randomUUID());
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));
        when(channel.open(workspace.getId(), ownerId, tab, expiresAt)).thenReturn(stream);

        RealtimeStream opened = service.execute(new OpenRealtimeChannelCommand(ownerId, workspace.getId(), tab, expiresAt));

        assertThat(opened).isEqualTo(stream);
        ArgumentCaptor<RealtimeMessage> message = ArgumentCaptor.forClass(RealtimeMessage.class);
        InOrder order = inOrder(channel);
        order.verify(channel).open(workspace.getId(), ownerId, tab, expiresAt);
        order.verify(channel).send(any(), message.capture());
        assertThat(message.getValue().type()).isEqualTo(RealtimeMessage.PRESENCE_SNAPSHOT);
    }

    @Test
    void aStrangerGets404AndNoStream() {
        when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));

        assertThatThrownBy(() -> service.execute(new OpenRealtimeChannelCommand(UUID.randomUUID(), workspace.getId(),
                UUID.randomUUID(), expiresAt)))
                .isInstanceOf(ResourceNotFoundException.class);

        verifyNoInteractions(channel);
    }
}
