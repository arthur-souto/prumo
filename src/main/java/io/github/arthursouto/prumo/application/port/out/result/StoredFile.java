package io.github.arthursouto.prumo.application.port.out.result;

import java.io.InputStream;

/** An open stored file and its size in bytes. Whoever receives it closes the stream. */
public record StoredFile(InputStream content, long size) {
}
