package io.github.arthursouto.prumo.application.port.out.result;

/** The bytes of a re-encoded image and their media type. */
public record OptimizedImage(byte[] content, String contentType) {
}
