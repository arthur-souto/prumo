package io.github.arthursouto.prumo.application.port.out.realtime;

/**
 * A payload that depends on the state of the board at the moment the event gets its version, so the event log builds
 * it itself, once it holds the workspace's sequencer, instead of the use case when it publishes. Without that, two
 * changes saved in one order but published in the other would tell the clients two different stories than the
 * database holds. It must not fail: it answers its fallback when it cannot read the state.
 */
public interface LatePayload {

    Object resolve();
}
