package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.OpenRealtimeChannelUseCase;
import io.github.arthursouto.prumo.application.port.in.command.OpenRealtimeChannelCommand;
import io.github.arthursouto.prumo.application.port.out.RealtimeChannelPort;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeMessage;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeStream;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;

import java.util.List;
import java.util.Map;

public class OpenRealtimeChannelService implements OpenRealtimeChannelUseCase {

    private final WorkspaceAccess access;
    private final RealtimeChannelPort channel;

    public OpenRealtimeChannelService(WorkspaceAccess access, RealtimeChannelPort channel) {
        this.access = access;
        this.channel = channel;
    }

    @Override
    public RealtimeStream execute(OpenRealtimeChannelCommand command) {
        access.require(command.userId(), command.workspaceId(), Permission.VIEW);

        // Registered before the snapshot is taken: a change in between reaches the stream before the snapshot, which
        // already includes it and replaces the client's state, so nothing is lost
        RealtimeStream stream = channel.open(command.workspaceId(), command.userId(), command.sessionId(), command.expiresAt());
        channel.send(stream, new RealtimeMessage(RealtimeMessage.PRESENCE_SNAPSHOT, Map.of("members", List.of())));
        return stream;
    }
}
