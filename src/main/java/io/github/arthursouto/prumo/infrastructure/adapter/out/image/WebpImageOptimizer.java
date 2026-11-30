package io.github.arthursouto.prumo.infrastructure.adapter.out.image;

import io.github.arthursouto.prumo.application.port.out.ImageOptimizerPort;
import io.github.arthursouto.prumo.application.port.out.result.OptimizedImage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Optional;
import java.util.concurrent.Semaphore;

/**
 * Converts PNG to lossless WebP, so screenshots keep every pixel, and JPEG to lossy WebP. The size is read from the
 * header before decoding, so an image with too many pixels is never decoded, and only a few conversions run at once,
 * because a decoded image takes far more memory than its file. Any failure keeps the original.
 */
public class WebpImageOptimizer implements ImageOptimizerPort {

    private static final Logger log = LoggerFactory.getLogger(WebpImageOptimizer.class);
    private static final String WEBP = "image/webp";
    private static final float LOSSLESS_EFFORT = 0.75f;

    private final float lossyQuality;
    private final long maxPixels;
    private final Semaphore slots;

    public WebpImageOptimizer(float lossyQuality, long maxPixels, int concurrency) {
        this.lossyQuality = lossyQuality;
        this.maxPixels = maxPixels;
        this.slots = new Semaphore(concurrency);
    }

    @Override
    public Optional<OptimizedImage> optimize(byte[] content, String contentType) {
        boolean lossless;

        if ("image/png".equals(contentType)) {
            lossless = true;
        } else if ("image/jpeg".equals(contentType) && !JpegOrientation.isRotated(content)) {
            lossless = false;
        } else {
            return Optional.empty();
        }

        try {
            slots.acquire();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }

        try {
            return decode(content).map(image -> new OptimizedImage(encode(image, lossless), WEBP));
        } catch (RuntimeException | LinkageError | OutOfMemoryError exception) {
            log.warn("Could not convert an evidence from {} to WebP; keeping the original", contentType, exception);
            return Optional.empty();
        } finally {
            slots.release();
        }
    }

    private Optional<BufferedImage> decode(byte[] content) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);

            if (!readers.hasNext()) {
                return Optional.empty();
            }

            ImageReader reader = readers.next();

            try {
                reader.setInput(input, true, true);

                if ((long) reader.getWidth(0) * reader.getHeight(0) > maxPixels) {
                    return Optional.empty();
                }

                return Optional.of(reader.read(0));
            } finally {
                reader.dispose();
            }
        } catch (IOException exception) {
            log.debug("Could not decode an evidence; keeping the original", exception);
            return Optional.empty();
        }
    }

    private byte[] encode(BufferedImage image, boolean lossless) {
        ImageWriter writer = ImageIO.getImageWritersByMIMEType(WEBP).next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionType(lossless ? "Lossless" : "Lossy");
        param.setCompressionQuality(lossless ? LOSSLESS_EFFORT : lossyQuality);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        try (ImageOutputStream output = ImageIO.createImageOutputStream(bytes)) {
            writer.setOutput(output);
            writer.write(null, new IIOImage(rgb(image), null, null), param);
        } catch (IOException exception) {
            throw new IllegalStateException("WebP encoding failed", exception);
        } finally {
            writer.dispose();
        }

        return bytes.toByteArray();
    }

    /** The encoder takes packed sRGB pixels; PNGs come in many layouts (palette, grey, 16 bits), so they are redrawn. */
    private static BufferedImage rgb(BufferedImage image) {
        int type = image.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;

        if (image.getType() == type) {
            return image;
        }

        BufferedImage converted = new BufferedImage(image.getWidth(), image.getHeight(), type);
        Graphics2D graphics = converted.createGraphics();

        try {
            graphics.drawImage(image, 0, 0, null);
        } finally {
            graphics.dispose();
        }

        return converted;
    }
}
