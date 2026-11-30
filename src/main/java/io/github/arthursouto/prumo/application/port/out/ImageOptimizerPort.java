package io.github.arthursouto.prumo.application.port.out;

import io.github.arthursouto.prumo.application.port.out.result.OptimizedImage;

import java.util.Optional;

/** Re-encodes an image into a lighter format before it is stored. */
public interface ImageOptimizerPort {

    /**
     * The re-encoded image, or empty when the type is not converted or the image cannot be: the caller then keeps the
     * original. Never throws for a bad image.
     */
    Optional<OptimizedImage> optimize(byte[] content, String contentType);
}
