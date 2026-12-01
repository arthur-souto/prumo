package io.github.arthursouto.prumo.application.port.in.command;

public record GetInviteByTokenQuery(String token) {

    @Override
    public String toString() {
        return "GetInviteByTokenQuery[token=***]";
    }
}
