package io.github.arthursouto.prumo.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.nio.file.Path;
import java.time.Duration;

/**
 * Where and how the evidence files are stored.
 *
 * @param driver       which storage adapter is active; {@code local} (the default) is the only one shipped
 * @param root         the folder of the {@code local} driver
 * @param maxFileSize  the largest file accepted
 * @param signedUrlTtl how long a temporary download URL lasts, for drivers that hand them out
 */
@ConfigurationProperties("app.storage")
public record StorageProperties(String driver, Path root, DataSize maxFileSize, Duration signedUrlTtl) {

    public StorageProperties {
        driver = driver == null ? "local" : driver;
        root = root == null ? Path.of("data", "evidencias") : root;
        maxFileSize = maxFileSize == null ? DataSize.ofMegabytes(10) : maxFileSize;
        signedUrlTtl = signedUrlTtl == null ? Duration.ofMinutes(5) : signedUrlTtl;
    }
}
