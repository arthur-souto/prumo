package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.SendPresenceHeartbeatUseCase;
import io.github.arthursouto.prumo.application.port.in.command.SendPresenceHeartbeatCommand;
import io.github.arthursouto.prumo.application.port.out.PresenceRegistryPort;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;

public class SendPresenceHeartbeatService implements SendPresenceHeartbeatUseCase {

    private final WorkspaceAccess access;
    private final PresenceRegistryPort registry;
    private final Presences presences;

    public SendPresenceHeartbeatService(WorkspaceAccess access, PresenceRegistryPort registry, Presences presences) {
        this.access = access;
        this.registry = registry;
        this.presences = presences;
    }

    @Override
    public void execute(SendPresenceHeartbeatCommand command) {
        // The rate limit comes first, so a flood costs no database reads; it is keyed by the authenticated user
        if (!registry.allowHeartbeat(command.userId(), command.sessionId())) {
            return;
        }

        access.require(command.userId(), command.workspaceId(), Permission.VIEW);
        presences.heartbeat(command.workspaceId(), command.userId(), command.sessionId(), command.storyKey());
    }
}
