package io.github.arthursouto.prumo.infrastructure.adapter.out.storage;

import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;
import io.github.arthursouto.prumo.application.port.out.result.StoredFile;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.stream.Stream;

/**
 * The default storage: files on a local folder, usually a Docker volume mounted at {@code /data/evidencias}.
 *
 * <p>A key becomes a path under the root, and any key that would land outside it ({@code ../}, an absolute path) is
 * rejected with {@link IllegalArgumentException}. Writes go to a temporary file in the target folder and are then
 * moved into place with an atomic move, so a reader never sees half a file and a failed upload leaves nothing behind.
 *
 * <p>Fits a single instance with a persistent disk. It does not fit serverless or ephemeral disks, nor several
 * replicas without a shared volume; use an object storage driver there.
 */
public class LocalDiskEvidenceStorage implements EvidenceStoragePort {

    private final Path root;

    /** Creates the root folder when missing and fails right away when the app cannot write to it. */
    public LocalDiskEvidenceStorage(Path root) {
        this.root = root.toAbsolutePath().normalize();

        try {
            Files.createDirectories(this.root);
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot create the evidence folder " + this.root
                    + "; check that the app user can write to it (see docs/evidencias.md)", exception);
        }

        if (!Files.isWritable(this.root)) {
            throw new IllegalStateException("The evidence folder " + this.root
                    + " is not writable by the app user (see docs/evidencias.md)");
        }
    }

    @Override
    public void put(String key, InputStream content, String contentType) {
        Path target = resolve(key);
        Path temporary = null;

        try {
            Files.createDirectories(target.getParent());
            temporary = Files.createTempFile(target.getParent(), ".upload-", ".tmp");
            Files.copy(content, temporary, StandardCopyOption.REPLACE_EXISTING);
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException exception) {
            deleteQuietly(temporary);
            throw new UncheckedIOException(exception);
        } catch (RuntimeException exception) {
            deleteQuietly(temporary);
            throw exception;
        }
    }

    @Override
    public StoredFile get(String key) {
        Path file = resolve(key);

        if (!Files.isRegularFile(file)) {
            throw new ResourceNotFoundException("Evidence file not found");
        }

        try {
            return new StoredFile(Files.newInputStream(file), Files.size(file));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    @Override
    public Stream<String> keysStoredBefore(Instant cutoff) {
        try {
            return Files.walk(root)
                    .filter(Files::isRegularFile)
                    .filter(file -> modifiedBefore(file, cutoff))
                    .map(file -> root.relativize(file).toString().replace(File.separatorChar, '/'));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static boolean modifiedBefore(Path file, Instant cutoff) {
        try {
            return Files.getLastModifiedTime(file).toInstant().isBefore(cutoff);
        } catch (IOException exception) {
            return false;
        }
    }

    private Path resolve(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Invalid storage key");
        }

        Path path;

        try {
            path = root.resolve(key).normalize();
        } catch (InvalidPathException exception) {
            throw new IllegalArgumentException("Invalid storage key", exception);
        }

        if (!path.startsWith(root) || path.equals(root)) {
            throw new IllegalArgumentException("Invalid storage key");
        }

        return path;
    }

    private static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }

        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // the temporary file is hidden and never served; a leftover does no harm
        }
    }
}
