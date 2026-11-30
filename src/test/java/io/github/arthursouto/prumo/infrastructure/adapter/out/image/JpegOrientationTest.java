package io.github.arthursouto.prumo.infrastructure.adapter.out.image;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class JpegOrientationTest {

    private final byte[] jpeg = Images.encode(Images.photo(16, 16), "jpg");

    @Test
    void aJpegWithoutExifIsUpright() {
        assertThat(JpegOrientation.isRotated(jpeg)).isFalse();
    }

    @Test
    void readsTheOrientationInBothByteOrders() {
        assertThat(JpegOrientation.isRotated(Images.withOrientation(jpeg, 6, false))).isTrue();
        assertThat(JpegOrientation.isRotated(Images.withOrientation(jpeg, 8, true))).isTrue();
        assertThat(JpegOrientation.isRotated(Images.withOrientation(jpeg, 1, false))).isFalse();
        assertThat(JpegOrientation.isRotated(Images.withOrientation(jpeg, 1, true))).isFalse();
    }

    @Test
    void truncatedOrGarbageBytesAreNotAnError() {
        byte[] rotated = Images.withOrientation(jpeg, 6, false);

        for (int length = 0; length < 30; length++) {
            assertThat(JpegOrientation.isRotated(Arrays.copyOf(rotated, length))).as("first %d bytes", length).isFalse();
        }
        for (int length = 30; length <= rotated.length; length++) {
            byte[] truncated = Arrays.copyOf(rotated, length);
            assertThatCode(() -> JpegOrientation.isRotated(truncated)).doesNotThrowAnyException();
        }
        assertThat(JpegOrientation.isRotated(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1, 0, 0})).isFalse();
    }
}
