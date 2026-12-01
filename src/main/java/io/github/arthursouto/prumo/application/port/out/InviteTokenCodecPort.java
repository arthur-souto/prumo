package io.github.arthursouto.prumo.application.port.out;

/**
 * Makes and hashes the secret that goes in an invite link.
 *
 * <p>{@link #generate()} returns a fresh random token with at least 256 bits of entropy, safe to put in a URL. Only
 * {@link #hash(String)} of it is stored, and an invite is always found by that hash, so the plain token cannot be
 * recovered from the database. The same input must always give the same hash.</p>
 */
public interface InviteTokenCodecPort {

    String generate();

    String hash(String rawToken);
}
