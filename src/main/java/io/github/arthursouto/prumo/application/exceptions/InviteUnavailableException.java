package io.github.arthursouto.prumo.application.exceptions;

/** The invite exists but cannot be used, for the reason given. Never carries the token. */
public class InviteUnavailableException extends RuntimeException {

    private final InviteRejection reason;

    public InviteUnavailableException(InviteRejection reason, String message) {
        super(message);
        this.reason = reason;
    }

    public InviteRejection getReason() {
        return reason;
    }
}
