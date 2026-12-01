package io.github.arthursouto.prumo.application.exceptions;

/** The current password given to change it does not match. Never carries the password. */
public class WrongPasswordException extends RuntimeException {

    public WrongPasswordException() {
        super("The current password is wrong");
    }
}
