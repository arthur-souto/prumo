package io.github.arthursouto.prumo.infrastructure.adapter.out.storage;

import io.github.arthursouto.prumo.application.port.out.MediaTypeDetectorPort;
import org.apache.tika.detect.Detector;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.mime.MediaType;
import org.apache.tika.mime.MimeTypes;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Optional;

/** Detects the type with Apache Tika's magic number database only: no file name and no client-sent type is given to it. */
@Component
public class TikaMediaTypeDetector implements MediaTypeDetectorPort {

    private final Detector detector = MimeTypes.getDefaultMimeTypes();

    @Override
    public Optional<String> detect(byte[] head) {
        try (InputStream content = new ByteArrayInputStream(head)) {
            MediaType type = detector.detect(content, new Metadata());

            return MediaType.OCTET_STREAM.equals(type) ? Optional.empty() : Optional.of(type.getBaseType().toString());
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
