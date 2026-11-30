package io.github.arthursouto.prumo.application.port.out;

import java.util.Optional;

/** Tells the real type of a file from its first bytes (magic numbers), ignoring whatever the client claimed. */
public interface MediaTypeDetectorPort {

    /** The media type, such as {@code image/png}, or empty when the bytes are not recognized. */
    Optional<String> detect(byte[] head);
}
