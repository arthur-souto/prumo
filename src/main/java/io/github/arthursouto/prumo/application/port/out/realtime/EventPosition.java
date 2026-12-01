package io.github.arthursouto.prumo.application.port.out.realtime;

/**
 * Where a workspace's event log stands: the {@code epoch} names the log (a new one at every start of the server) and
 * {@code version} is the last event published in it. Versions of different epochs cannot be compared.
 */
public record EventPosition(String epoch, long version) {
}
