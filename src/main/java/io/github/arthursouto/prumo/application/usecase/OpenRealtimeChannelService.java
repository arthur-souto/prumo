package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.OpenRealtimeChannelUseCase;
import io.github.arthursouto.prumo.application.port.in.command.OpenRealtimeChannelCommand;
import io.github.arthursouto.prumo.application.port.out.RealtimeChannelPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceEventPort;
import io.github.arthursouto.prumo.application.port.out.realtime.PresencePayloads;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeStream;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;


public class OpenRealtimeChannelService implements OpenRealtimeChannelUseCase {

    private final WorkspaceAccess access;
    private final RealtimeChannelPort channel;
    private final Presences presences;
    private final WorkspaceEventPort events;

    public OpenRealtimeChannelService(WorkspaceAccess access, RealtimeChannelPort channel, Presences presences, WorkspaceEventPort events) {
        this.access = access;
        this.channel = channel;
        this.presences = presences;
        this.events = events;
    }

    @Override
    public RealtimeStream execute(OpenRealtimeChannelCommand command) {
        access.require(command.userId(), command.workspaceId(), Permission.VIEW);

        // All on the workspace's sequencer: the stream gets the snapshot, then workspace.sync and the replay, and only
        // then live board events. A presence change in between reaches the stream before the snapshot, which already
        // includes it and replaces the client's state, so nothing is lost
        return events.join(command.workspaceId(), command.resumeFrom(), () -> {
            RealtimeStream stream = channel.open(command.workspaceId(), command.userId(), command.sessionId(), command.expiresAt());
            channel.send(stream, PresencePayloads.snapshot(presences.connected(command.workspaceId(), command.userId(), command.sessionId())));
            return stream;
        });
    }
}
