package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.ChangePasswordCommand;

/**
 * Replaces the password after checking the current one ({@link io.github.arthursouto.prumo.application.exceptions.WrongPasswordException}
 * otherwise). Every session of the account is ended, so a stolen session does not outlive the change. An account that
 * only signs in with GitHub has no password to change (422).
 */
public interface ChangePasswordUseCase {

    void execute(ChangePasswordCommand command);
}
