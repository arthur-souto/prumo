package io.github.arthursouto.prumo.infrastructure.config;

import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;
import io.github.arthursouto.prumo.application.port.out.ImageOptimizerPort;
import io.github.arthursouto.prumo.infrastructure.adapter.out.image.WebpImageOptimizer;
import io.github.arthursouto.prumo.infrastructure.adapter.out.storage.LocalDiskEvidenceStorage;
import io.github.arthursouto.prumo.infrastructure.adapter.out.storage.S3EvidenceStorage;
import jakarta.servlet.MultipartConfigElement;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.servlet.MultipartConfigFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.util.Optional;

/**
 * Picks the evidence storage driver from {@code app.storage.driver}: {@code local} (the default) or {@code s3}. Each
 * driver registers its bean with {@link ConditionalOnProperty}; the rest of the app only knows {@link EvidenceStoragePort}.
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

    /**
     * The checksums the SDK adds by default since 2.30 are turned down to "when required": several S3 compatible
     * services (Backblaze B2, older MinIO) refuse the new headers.
     */
    @Bean
    @ConditionalOnProperty(prefix = "app.storage", name = "driver", havingValue = "s3")
    EvidenceStoragePort s3EvidenceStorage(StorageProperties properties) {
        StorageProperties.S3 s3 = properties.s3();

        if (s3.bucket() == null || s3.bucket().isBlank()) {
            throw new IllegalStateException("app.storage.s3.bucket (PRUMO_STORAGE_S3_BUCKET) is required by the s3 driver");
        }

        Region region = Region.of(s3.region());
        AwsCredentialsProvider credentials = credentials(s3);
        S3Configuration configuration = S3Configuration.builder().pathStyleAccessEnabled(s3.pathStyle()).build();

        S3ClientBuilder client = S3Client.builder()
                .region(region)
                .credentialsProvider(credentials)
                .serviceConfiguration(configuration)
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED);
        S3Presigner.Builder presigner = S3Presigner.builder()
                .region(region)
                .credentialsProvider(credentials)
                .serviceConfiguration(configuration);

        if (s3.endpoint() != null) {
            client.endpointOverride(s3.endpoint());
            presigner.endpointOverride(s3.publicEndpoint() != null ? s3.publicEndpoint() : s3.endpoint());
        } else if (s3.publicEndpoint() != null) {
            presigner.endpointOverride(s3.publicEndpoint());
        }

        return new S3EvidenceStorage(client.build(), presigner.build(), s3.bucket(), s3.prefix(), s3.signedUrls());
    }

    private static AwsCredentialsProvider credentials(StorageProperties.S3 s3) {
        if (s3.accessKeyId() == null || s3.accessKeyId().isBlank()) {
            return DefaultCredentialsProvider.builder().build();
        }

        return StaticCredentialsProvider.create(AwsBasicCredentials.create(s3.accessKeyId(), s3.secretAccessKey()));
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
