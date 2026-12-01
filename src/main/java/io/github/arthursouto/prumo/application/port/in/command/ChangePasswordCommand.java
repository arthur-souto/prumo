package io.github.arthursouto.prumo.application.port.in.command;

import java.util.UUID;

public record ChangePasswordCommand(UUID userId, String currentPassword, String newPassword) {

    @Override
    public String toString() {
        return "ChangePasswordCommand[userId=" + userId + ", currentPassword=***, newPassword=***]";
    }
}
