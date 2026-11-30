package io.github.arthursouto.prumo.infrastructure.adapter.out.storage;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class TikaMediaTypeDetectorTest {

    private final TikaMediaTypeDetector detector = new TikaMediaTypeDetector();

    static byte[] png() {
        return new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R'};
    }

    static byte[] jpeg() {
        return new byte[] {(byte) 0xff, (byte) 0xd8, (byte) 0xff, (byte) 0xe0, 0, 0x10, 'J', 'F', 'I', 'F', 0};
    }

    static byte[] webp() {
        return new byte[] {'R', 'I', 'F', 'F', 0x24, 0, 0, 0, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '};
    }

    @Test
    void recognizesTheAcceptedImagesByTheirFirstBytes() {
        assertThat(detector.detect(png())).contains("image/png");
        assertThat(detector.detect(jpeg())).contains("image/jpeg");
        assertThat(detector.detect(webp())).contains("image/webp");
    }

    @Test
    void reportsOtherImagesAsWhatTheyAreSoTheUseCaseCanRefuseThem() {
        assertThat(detector.detect("GIF89a....".getBytes(StandardCharsets.US_ASCII))).contains("image/gif");
    }

    @Test
    void unknownBytesAndEmptyFilesHaveNoType() {
        assertThat(detector.detect(new byte[] {1, 2, 3, 4, 5})).isEmpty();
        assertThat(detector.detect(new byte[0])).isEmpty();
    }
}
