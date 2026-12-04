package io.github.arthursouto.prumo.application.exceptions;

/** One message for unknown, expired and revoked tokens, so a caller cannot tell which. */
public class InvalidPersonalAccessTokenException extends RuntimeException {

    public InvalidPersonalAccessTokenException() {
        super("Invalid personal access token");
    }
}
