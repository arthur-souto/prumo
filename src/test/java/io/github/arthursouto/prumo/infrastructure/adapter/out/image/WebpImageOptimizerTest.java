package io.github.arthursouto.prumo.infrastructure.adapter.out.image;

import io.github.arthursouto.prumo.application.port.out.result.OptimizedImage;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class WebpImageOptimizerTest {

    private final WebpImageOptimizer optimizer = new WebpImageOptimizer(0.85f, 20_000_000L, 1);

    private static void assertSamePixels(BufferedImage expected, BufferedImage actual) {
        assertThat(actual.getWidth()).isEqualTo(expected.getWidth());
        assertThat(actual.getHeight()).isEqualTo(expected.getHeight());
        for (int y = 0; y < expected.getHeight(); y++) {
            for (int x = 0; x < expected.getWidth(); x++) {
                int wanted = expected.getRGB(x, y);
                int got = actual.getRGB(x, y);

                if (wanted >>> 24 == 0) {
                    assertThat(got >>> 24).as("alpha of pixel %d,%d", x, y).isZero();
                } else {
                    assertThat(got).as("pixel %d,%d", x, y).isEqualTo(wanted);
                }
            }
        }
    }

    @Test
    void aPngScreenshotBecomesASmallerLosslessWebpWithTheSamePixels() {
        BufferedImage screenshot = Images.screenshot(320, 200, false);
        byte[] png = Images.encode(screenshot, "png");

        OptimizedImage webp = optimizer.optimize(png, "image/png").orElseThrow();

        assertThat(webp.contentType()).isEqualTo("image/webp");
        assertThat(Images.isWebp(webp.content())).isTrue();
        assertThat(webp.content().length).isLessThan(png.length);
        assertSamePixels(screenshot, Images.decode(webp.content()));
    }

    @Test
    void transparencyIsKept() {
        BufferedImage screenshot = Images.screenshot(120, 80, true);

        OptimizedImage webp = optimizer.optimize(Images.encode(screenshot, "png"), "image/png").orElseThrow();

        BufferedImage decoded = Images.decode(webp.content());
        assertThat(decoded.getColorModel().hasAlpha()).isTrue();
        assertThat(decoded.getRGB(2, 40) >>> 24).isZero();
        assertThat(decoded.getRGB(20, 20) >>> 24).isEqualTo(255);
        assertSamePixels(screenshot, decoded);
    }

    @Test
    void aPalettedPngKeepsItsColours() {
        BufferedImage paletted = new BufferedImage(64, 64, BufferedImage.TYPE_BYTE_INDEXED);
        paletted.createGraphics().drawImage(Images.screenshot(64, 64, false), 0, 0, null);

        assertThat(optimizer.optimize(Images.encode(paletted, "png"), "image/png"))
                .hasValueSatisfying(image -> assertSamePixels(paletted, Images.decode(image.content())));
    }

    @Test
    void aGreyPngKeepsTheGreyLevelsABrowserShows() {
        BufferedImage grey = new BufferedImage(64, 64, BufferedImage.TYPE_BYTE_GRAY);
        grey.createGraphics().drawImage(Images.screenshot(64, 64, false), 0, 0, null);

        BufferedImage decoded = Images.decode(optimizer.optimize(Images.encode(grey, "png"), "image/png").orElseThrow().content());

        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                int level = grey.getRaster().getSample(x, y, 0);
                assertThat(decoded.getRGB(x, y) & 0xFFFFFF).as("pixel %d,%d", x, y).isEqualTo(level << 16 | level << 8 | level);
            }
        }
    }

    @Test
    void aJpegPhotoBecomesALossyWebpOfTheSameSize() {
        byte[] jpeg = Images.encode(Images.photo(256, 256), "jpg");

        OptimizedImage webp = optimizer.optimize(jpeg, "image/jpeg").orElseThrow();

        assertThat(Images.isWebp(webp.content())).isTrue();
        BufferedImage decoded = Images.decode(webp.content());
        assertThat(decoded.getWidth()).isEqualTo(256);
        assertThat(decoded.getHeight()).isEqualTo(256);
    }

    @Test
    void aRotatedJpegIsKeptAsItCame() {
        byte[] jpeg = Images.withOrientation(Images.encode(Images.photo(64, 32), "jpg"), 6, false);

        assertThat(optimizer.optimize(jpeg, "image/jpeg")).isEmpty();
    }

    @Test
    void aWebpIsNotConvertedAgain() {
        byte[] webp = optimizer.optimize(Images.encode(Images.screenshot(64, 64, false), "png"), "image/png").orElseThrow().content();

        assertThat(optimizer.optimize(webp, "image/webp")).isEmpty();
    }

    @Test
    void anImageWithTooManyPixelsIsNeverDecoded() {
        WebpImageOptimizer small = new WebpImageOptimizer(0.85f, 64 * 64 - 1, 1);

        assertThat(small.optimize(Images.encode(Images.screenshot(64, 64, false), "png"), "image/png")).isEmpty();
        assertThat(new WebpImageOptimizer(0.85f, 64 * 64, 1).optimize(Images.encode(Images.screenshot(64, 64, false), "png"), "image/png")).isPresent();
    }

    @Test
    void bytesThatAreNotARealImageKeepTheOriginal() {
        byte[] fakePng = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R', 1, 2, 3};
        byte[] png = Images.encode(Images.screenshot(64, 64, false), "png");

        assertThat(optimizer.optimize(fakePng, "image/png")).isEmpty();
        assertThat(optimizer.optimize(java.util.Arrays.copyOf(png, png.length / 2), "image/png")).isEmpty();
        assertThat(optimizer.optimize("not an image".getBytes(StandardCharsets.UTF_8), "image/jpeg")).isEmpty();
    }
}
