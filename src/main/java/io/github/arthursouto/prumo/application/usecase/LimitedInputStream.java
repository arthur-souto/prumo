package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.exceptions.EvidenceRejectedException;
import io.github.arthursouto.prumo.application.exceptions.EvidenceRejection;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Counts the bytes read and fails as soon as the file goes over the limit, so nothing larger is ever held. */
final class LimitedInputStream extends FilterInputStream {

    private final long limit;
    private long count;

    LimitedInputStream(InputStream in, long limit) {
        super(in);
        this.limit = limit;
    }

    @Override
    public int read() throws IOException {
        int value = super.read();

        if (value != -1) {
            counted(1);
        }

        return value;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        int read = super.read(buffer, offset, length);

        if (read > 0) {
            counted(read);
        }

        return read;
    }

    private void counted(int bytes) {
        count += bytes;

        if (count > limit) {
            throw new EvidenceRejectedException(EvidenceRejection.TOO_LARGE, "The file is larger than " + limit + " bytes");
        }
    }
}
