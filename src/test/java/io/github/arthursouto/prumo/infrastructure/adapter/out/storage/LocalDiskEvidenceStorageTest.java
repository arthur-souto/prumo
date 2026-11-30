package io.github.arthursouto.prumo.infrastructure.adapter.out.storage;

import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class LocalDiskEvidenceStorageTest extends EvidenceStorageContractTest {

    @TempDir
    Path folder;

    private Path root;

    @Override
    protected EvidenceStoragePort createStorage() {
        root = folder.resolve("evidencias");
        return new LocalDiskEvidenceStorage(root);
    }

    private List<Path> filesUnder(Path path) throws IOException {
        try (Stream<Path> walk = Files.walk(path)) {
            return walk.filter(Files::isRegularFile).toList();
        }
    }

    @Test
    void createsTheRootFolderWhenItIsMissing() {
        assertThat(root).isDirectory();
    }

    @Test
    void aKeyBecomesAPathUnderTheRoot() throws Exception {
        storage.put("2026/11/shot.png", bytes("png"), "image/png");

        assertThat(root.resolve("2026/11/shot.png")).hasContent("png");
    }

    @Test
    void aTraversalKeyWritesNothingOutsideTheRoot() throws Exception {
        assertThatThrownBy(() -> storage.put("../outside.png", bytes("x"), "image/png")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.put("2026/..", bytes("x"), "image/png")).isInstanceOf(IllegalArgumentException.class);

        assertThat(folder.resolve("outside.png")).doesNotExist();
        assertThat(filesUnder(folder)).isEmpty();
    }

    @Test
    void theFileOnlyAppearsUnderItsKeyOnceItIsComplete() throws Exception {
        Path target = root.resolve("2026/11/atomic.png");
        AtomicBoolean visibleWhileWriting = new AtomicBoolean(false);
        InputStream watching = new FilterInputStream(bytes("x".repeat(100_000))) {
            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                visibleWhileWriting.compareAndSet(false, Files.exists(target));
                return super.read(buffer, offset, length);
            }
        };

        storage.put("2026/11/atomic.png", watching, "image/png");

        assertThat(visibleWhileWriting).isFalse();
        assertThat(Files.size(target)).isEqualTo(100_000);
    }

    @Test
    void noTemporaryFileIsLeftAfterASuccessOrAFailure() throws Exception {
        storage.put("2026/11/ok.png", bytes("ok"), "image/png");
        assertThatThrownBy(() -> storage.put("2026/11/broken.png", failingAfter("half"), "image/png"))
                .isInstanceOf(IllegalStateException.class);

        assertThat(filesUnder(root)).containsExactly(root.resolve("2026/11/ok.png"));
    }

    @Test
    void listsByTheFileModificationTimeAndIncludesLeftoverTemporaryFiles() throws Exception {
        Instant now = Instant.now();
        storage.put("2026/11/old.png", bytes("old"), "image/png");
        storage.put("2026/11/new.png", bytes("new"), "image/png");
        Path leftover = Files.writeString(root.resolve("2026/11/.upload-123.tmp"), "half");
        Files.setLastModifiedTime(root.resolve("2026/11/old.png"), FileTime.from(now.minus(Duration.ofDays(3))));
        Files.setLastModifiedTime(leftover, FileTime.from(now.minus(Duration.ofDays(3))));

        List<String> keys;
        try (Stream<String> listed = storage.keysStoredBefore(now.minus(Duration.ofDays(1)))) {
            keys = listed.toList();
        }

        assertThat(keys).containsExactlyInAnyOrder("2026/11/old.png", "2026/11/.upload-123.tmp");
        storage.delete("2026/11/.upload-123.tmp");
        assertThat(leftover).doesNotExist();
    }

    @Test
    void neverHandsOutASignedUrl() {
        assertThat(storage.signedUrl("2026/11/x.png", Duration.ofMinutes(5))).isEmpty();
    }

    @Test
    void failsAtStartupWhenTheRootIsNotWritable() throws Exception {
        assumeTrue(FileSystems.getDefault().supportedFileAttributeViews().contains("posix"), "needs POSIX permissions");
        Path readOnly = Files.createDirectory(folder.resolve("read-only"));
        Files.setPosixFilePermissions(readOnly, PosixFilePermissions.fromString("r-xr-xr-x"));
        assumeTrue(!Files.isWritable(readOnly), "running as a user that ignores permissions (root)");

        try {
            assertThatThrownBy(() -> new LocalDiskEvidenceStorage(readOnly))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("not writable");
            assertThatThrownBy(() -> new LocalDiskEvidenceStorage(readOnly.resolve("child")))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Cannot create");
        } finally {
            Files.setPosixFilePermissions(readOnly, PosixFilePermissions.fromString("rwxr-xr-x"));
        }
    }
}
