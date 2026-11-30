package io.github.arthursouto.prumo.infrastructure.adapter.out.image;

/**
 * Reads the EXIF orientation of a JPEG. Browsers rotate a JPEG by it, but decoding ignores it and WebP drops it, so a
 * rotated photo is kept as it came instead of being converted sideways.
 */
final class JpegOrientation {

    private static final int ORIENTATION_TAG = 0x0112;
    private static final int UPRIGHT = 1;

    private JpegOrientation() {
    }

    static boolean isRotated(byte[] jpeg) {
        int position = 2;

        while (position + 4 <= jpeg.length && unsigned(jpeg[position]) == 0xFF) {
            int marker = unsigned(jpeg[position + 1]);
            int length = bigEndian(jpeg, position + 2, 2);

            if (marker == 0xDA || length < 2) {
                return false;
            }

            if (marker == 0xE1 && isExif(jpeg, position + 4)) {
                return orientation(jpeg, position + 10, position + 2 + length) != UPRIGHT;
            }

            position += 2 + length;
        }

        return false;
    }

    private static boolean isExif(byte[] jpeg, int start) {
        return start + 6 <= jpeg.length
                && jpeg[start] == 'E' && jpeg[start + 1] == 'x' && jpeg[start + 2] == 'i' && jpeg[start + 3] == 'f'
                && jpeg[start + 4] == 0 && jpeg[start + 5] == 0;
    }

    private static int orientation(byte[] jpeg, int tiff, int end) {
        int limit = Math.min(end, jpeg.length);

        if (tiff + 8 > limit) {
            return UPRIGHT;
        }

        boolean little = jpeg[tiff] == 'I' && jpeg[tiff + 1] == 'I';
        int directory = tiff + read(jpeg, tiff + 4, 4, little);

        if (directory < tiff || directory + 2 > limit) {
            return UPRIGHT;
        }

        int entries = read(jpeg, directory, 2, little);

        for (int index = 0; index < entries; index++) {
            int entry = directory + 2 + index * 12;

            if (entry + 12 > limit) {
                return UPRIGHT;
            }

            if (read(jpeg, entry, 2, little) == ORIENTATION_TAG) {
                return read(jpeg, entry + 8, 2, little);
            }
        }

        return UPRIGHT;
    }

    private static int read(byte[] bytes, int start, int size, boolean little) {
        return little ? littleEndian(bytes, start, size) : bigEndian(bytes, start, size);
    }

    private static int bigEndian(byte[] bytes, int start, int size) {
        int value = 0;

        for (int index = 0; index < size; index++) {
            value = (value << 8) | unsigned(bytes[start + index]);
        }

        return value;
    }

    private static int littleEndian(byte[] bytes, int start, int size) {
        int value = 0;

        for (int index = size - 1; index >= 0; index--) {
            value = (value << 8) | unsigned(bytes[start + index]);
        }

        return value;
    }

    private static int unsigned(byte value) {
        return value & 0xFF;
    }
}
