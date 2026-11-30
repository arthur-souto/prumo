package io.github.arthursouto.prumo.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;

/**
 * Where and how the evidence files are stored.
 *
 * @param driver       which storage adapter is active: {@code local} (the default) or {@code s3}
 * @param root         the folder of the {@code local} driver
 * @param s3           the bucket of the {@code s3} driver
 * @param maxFileSize  the largest file accepted
 * @param signedUrlTtl how long a temporary download URL lasts, for drivers that hand them out
 * @param webp         the conversion of the uploaded images to WebP
 * @param cleanup      the daily removal of stored files that no evidence points to
 */
@ConfigurationProperties("app.storage")
public record StorageProperties(String driver, Path root, S3 s3, DataSize maxFileSize, Duration signedUrlTtl, Webp webp, Cleanup cleanup) {

    public StorageProperties {
        driver = driver == null ? "local" : driver;
        root = root == null ? Path.of("data", "evidencias") : root;
        s3 = s3 == null ? new S3(null, null, null, null, null, null, null, null, null) : s3;
        maxFileSize = maxFileSize == null ? DataSize.ofMegabytes(10) : maxFileSize;
        signedUrlTtl = signedUrlTtl == null ? Duration.ofMinutes(5) : signedUrlTtl;
        webp = webp == null ? new Webp(null, null, null, null) : webp;
        cleanup = cleanup == null ? new Cleanup(null) : cleanup;
    }

    /**
     * Whether it runs ({@code enabled}) is read by the nightly maintenance itself, and when by {@code app.storage.maintenance}.
     *
     * @param grace files younger than this are never touched, since an upload stores the file before its record
     */
    public record Cleanup(Duration grace) {

        public Cleanup {
            grace = grace == null ? Duration.ofDays(1) : grace;
        }
    }

    /**
     * Credentials come only from the environment. When the access key is blank, the AWS default chain is used (instance
     * role, {@code AWS_*} variables), which is what an app running on AWS wants.
     *
     * @param endpoint        the S3 API of the provider; blank for AWS itself
     * @param publicEndpoint  the address the browser downloads from, when it differs from {@code endpoint} (a bucket
     *                        reached by the backend inside Docker under another host name); blank uses {@code endpoint}
     * @param region          the bucket region; {@code auto} for Cloudflare R2
     * @param bucket          the bucket, which must exist; the app does not create it
     * @param prefix          a folder inside the bucket for the evidences, so the bucket can hold other data
     * @param accessKeyId     the access key
     * @param secretAccessKey the secret key
     * @param pathStyle       {@code endpoint/bucket/key} addressing instead of {@code bucket.endpoint/key}; MinIO and
     *                        RustFS need it
     * @param signedUrls      whether downloads are redirected to presigned URLs; off streams them through the API, for
     *                        a bucket the browser cannot reach
     */
    public record S3(URI endpoint, URI publicEndpoint, String region, String bucket, String prefix, String accessKeyId,
                     String secretAccessKey, Boolean pathStyle, Boolean signedUrls) {

        public S3 {
            region = region == null || region.isBlank() ? "us-east-1" : region;
            prefix = prefix == null ? "" : prefix;
            pathStyle = pathStyle != null && pathStyle;
            signedUrls = signedUrls == null || signedUrls;
        }
    }

    /**
     * @param enabled     whether PNG and JPEG are converted; the original is kept when the WebP is not smaller
     * @param quality     the lossy quality used for JPEG, from 0 to 1; PNG is always converted without loss
     * @param maxPixels   images with more pixels are stored as they came, without being decoded
     * @param concurrency how many conversions run at the same time
     */
    public record Webp(Boolean enabled, Float quality, Long maxPixels, Integer concurrency) {

        public Webp {
            enabled = enabled == null || enabled;
            quality = quality == null ? 0.85f : quality;
            maxPixels = maxPixels == null ? 20_000_000L : maxPixels;
            concurrency = concurrency == null ? 1 : concurrency;
        }
    }
}
