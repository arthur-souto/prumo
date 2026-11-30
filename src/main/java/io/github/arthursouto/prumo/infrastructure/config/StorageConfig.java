package io.github.arthursouto.prumo.infrastructure.config;

import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;
import io.github.arthursouto.prumo.application.port.out.ImageOptimizerPort;
import io.github.arthursouto.prumo.infrastructure.adapter.out.image.WebpImageOptimizer;
import io.github.arthursouto.prumo.infrastructure.adapter.out.storage.LocalDiskEvidenceStorage;
import jakarta.servlet.MultipartConfigElement;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.servlet.MultipartConfigFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

import java.util.Optional;

/**
 * Picks the evidence storage driver from {@code app.storage.driver}. Each driver registers its bean with
 * {@link ConditionalOnProperty}; the rest of the app only knows {@link EvidenceStoragePort}.
 */
@Configuration
@EnableConfigurationProperties(StorageProperties.class)
public class StorageConfig {

    /** Room for the multipart boundaries and headers around a file at the size limit. */
    private static final DataSize MULTIPART_OVERHEAD = DataSize.ofMegabytes(1);

    @Bean
    @ConditionalOnProperty(prefix = "app.storage", name = "driver", havingValue = "local", matchIfMissing = true)
    EvidenceStoragePort localDiskEvidenceStorage(StorageProperties properties) {
        return new LocalDiskEvidenceStorage(properties.root());
    }

    @Bean
    ImageOptimizerPort imageOptimizer(StorageProperties properties) {
        StorageProperties.Webp webp = properties.webp();

        if (!webp.enabled()) {
            return (content, contentType) -> Optional.empty();
        }

        return new WebpImageOptimizer(webp.quality(), webp.maxPixels(), webp.concurrency());
    }

    @Bean
    MultipartConfigElement multipartConfigElement(StorageProperties properties) {
        MultipartConfigFactory factory = new MultipartConfigFactory();
        factory.setMaxFileSize(properties.maxFileSize());
        factory.setMaxRequestSize(DataSize.ofBytes(properties.maxFileSize().toBytes() + MULTIPART_OVERHEAD.toBytes()));

        return factory.createMultipartConfig();
    }
}
