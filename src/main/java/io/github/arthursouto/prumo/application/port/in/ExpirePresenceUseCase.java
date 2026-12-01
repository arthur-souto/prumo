package io.github.arthursouto.prumo.application.port.in;

/**
 * Removes the browser tabs that stopped sending heartbeats for the presence timeout, or whose stream closed longer ago
 * than the disconnect grace, in every workspace, and tells the other members who went offline. Run by a scheduler.
 */
public interface ExpirePresenceUseCase {

    void execute();
}
