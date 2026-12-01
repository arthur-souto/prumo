package io.github.arthursouto.prumo.application.port.in.command;

import java.util.UUID;

public record AcceptInviteCommand(UUID userId, String token) {

    @Override
    public String toString() {
        return "AcceptInviteCommand[userId=" + userId + ", token=***]";
    }
}
