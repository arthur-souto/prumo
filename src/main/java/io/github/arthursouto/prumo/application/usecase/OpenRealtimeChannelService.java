package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.OpenRealtimeChannelUseCase;
import io.github.arthursouto.prumo.application.port.in.command.OpenRealtimeChannelCommand;
import io.github.arthursouto.prumo.application.port.out.RealtimeChannelPort;
import io.github.arthursouto.prumo.application.port.out.realtime.PresencePayloads;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeStream;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;


public class OpenRealtimeChannelService implements OpenRealtimeChannelUseCase {

    private final WorkspaceAccess access;
    private final RealtimeChannelPort channel;
    private final Presences presences;

    public OpenRealtimeChannelService(WorkspaceAccess access, RealtimeChannelPort channel, Presences presences) {
        this.access = access;
        this.channel = channel;
        this.presences = presences;
    }

    @Override
    public RealtimeStream execute(OpenRealtimeChannelCommand command) {
        access.require(command.userId(), command.workspaceId(), Permission.VIEW);

        // Registered before the snapshot is taken: a change in between reaches the stream before the snapshot, which
        // already includes it and replaces the client's state, so nothing is lost
        RealtimeStream stream = channel.open(command.workspaceId(), command.userId(), command.sessionId(), command.expiresAt());
        channel.send(stream, PresencePayloads.snapshot(presences.connected(command.workspaceId(), command.userId(), command.sessionId())));
        return stream;
    }
}
