package io.github.arthursouto.prumo.infrastructure.adapter.out.storage;

import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;
import io.github.arthursouto.prumo.application.port.out.result.StoredFile;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Stores the evidence files in an S3 compatible bucket: AWS S3, Cloudflare R2, Backblaze B2, MinIO, RustFS and others.
 *
 * <p>A key becomes the object {@code prefix + key}. The prefix lets the evidences share a bucket with other data, and
 * the listing used by the orphan cleanup only returns objects under it that are shaped like an evidence key
 * ({@code year/month/name}), so nothing else in the bucket is ever removed.
 *
 * <p>A {@code PutObject} is atomic: the object is either fully there or not at all. The content is read before the
 * request, so a stream that fails midway sends nothing. Downloads go straight from the bucket to the browser through
 * presigned URLs, unless they are turned off (for a bucket the browser cannot reach), in which case the API streams
 * the file.
 */
public class S3EvidenceStorage implements EvidenceStoragePort, AutoCloseable {

    private static final Pattern EVIDENCE_KEY = Pattern.compile("\\d{4}/\\d{2}/[^/]+");
    private static final String CACHE_CONTROL = "private, max-age=3600";

    private final S3Client client;
    private final S3Presigner presigner;
    private final String bucket;
    private final String prefix;
    private final boolean signedUrls;

    /** Fails right away when the bucket cannot be reached with the given credentials. */
    public S3EvidenceStorage(S3Client client, S3Presigner presigner, String bucket, String prefix, boolean signedUrls) {
        this.client = client;
        this.presigner = presigner;
        this.bucket = bucket;
        this.prefix = normalized(prefix);
        this.signedUrls = signedUrls;

        try {
            client.headBucket(request -> request.bucket(bucket));
        } catch (SdkException exception) {
            throw new IllegalStateException("Cannot reach the evidence bucket '" + bucket
                    + "'; check the endpoint, the credentials and that the bucket exists (see docs/storage-de-evidencias.md)", exception);
        }
    }

    @Override
    public void put(String key, InputStream content, String contentType) {
        String object = object(key);
        byte[] bytes;

        try {
            bytes = content.readAllBytes();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }

        client.putObject(request -> request.bucket(bucket).key(object).contentType(contentType).cacheControl(CACHE_CONTROL)
                .contentDisposition("inline"), RequestBody.fromBytes(bytes));
    }

    @Override
    public StoredFile get(String key) {
        String object = object(key);

        try {
            ResponseInputStream<GetObjectResponse> content = client.getObject(request -> request.bucket(bucket).key(object));
            return new StoredFile(content, content.response().contentLength());
        } catch (NoSuchKeyException exception) {
            throw new ResourceNotFoundException("Evidence file not found");
        }
    }

    @Override
    public void delete(String key) {
        String object = object(key);
        client.deleteObject(request -> request.bucket(bucket).key(object));
    }

    @Override
    public Stream<String> keysStoredBefore(Instant cutoff) {
        return client.listObjectsV2Paginator(request -> request.bucket(bucket).prefix(prefix))
                .contents()
                .stream()
                .filter(object -> object.lastModified().isBefore(cutoff))
                .map(object -> object.key().substring(prefix.length()))
                .filter(key -> EVIDENCE_KEY.matcher(key).matches());
    }

    @Override
    public Optional<URI> signedUrl(String key, Duration ttl) {
        if (!signedUrls) {
            return Optional.empty();
        }

        String object = object(key);

        try {
            return Optional.of(presigner.presignGetObject(request -> request.signatureDuration(ttl)
                    .getObjectRequest(get -> get.bucket(bucket).key(object))).url().toURI());
        } catch (URISyntaxException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @Override
    public void close() {
        presigner.close();
        client.close();
    }

    private String object(String key) {
        if (key == null || key.isBlank() || key.startsWith("/") || key.contains("\\")
                || Arrays.stream(key.split("/")).anyMatch(segment -> segment.isEmpty() || segment.equals(".") || segment.equals(".."))) {
            throw new IllegalArgumentException("Invalid storage key");
        }

        return prefix + key;
    }

    private static String normalized(String prefix) {
        if (prefix == null) {
            return "";
        }

        String trimmed = prefix.strip().replaceAll("^/+|/+$", "");
        return trimmed.isEmpty() ? "" : trimmed + "/";
    }
}
