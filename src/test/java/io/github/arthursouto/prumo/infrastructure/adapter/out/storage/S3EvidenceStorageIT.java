package io.github.arthursouto.prumo.infrastructure.adapter.out.storage;

import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The s3 driver against a real S3 compatible server. It passes the same contract as the disk driver; each test gets
 * its own prefix in a shared bucket, which also shows that a prefix keeps the evidences apart from other data.
 */
@Testcontainers
class S3EvidenceStorageIT extends EvidenceStorageContractTest {

    private static final String BUCKET = "prumo-evidencias";

    @Container
    static final RustFs RUSTFS = new RustFs();

    private final HttpClient http = HttpClient.newHttpClient();
    private S3Client client;
    private String prefix;

    @BeforeAll
    static void bucket() {
        RUSTFS.createBucket(BUCKET);
    }

    @Override
    protected EvidenceStoragePort createStorage() {
        client = RUSTFS.client();
        prefix = "test-" + UUID.randomUUID() + "/evidencias";
        return new S3EvidenceStorage(client, RUSTFS.presigner(RUSTFS.endpoint()), BUCKET, prefix, true);
    }

    @AfterEach
    void close() throws Exception {
        ((AutoCloseable) storage).close();
    }

    private List<String> keysStoredBefore(EvidenceStoragePort target, Instant cutoff) {
        try (Stream<String> keys = target.keysStoredBefore(cutoff)) {
            return keys.toList();
        }
    }

    @Test
    void aKeyBecomesAnObjectUnderThePrefixWithItsTypeAndCacheHeaders() {
        storage.put("2026/11/shot.webp", bytes("webp bytes"), "image/webp");

        var head = client.headObject(request -> request.bucket(BUCKET).key(prefix + "/2026/11/shot.webp"));

        assertThat(head.contentType()).isEqualTo("image/webp");
        assertThat(head.cacheControl()).isEqualTo("private, max-age=3600");
        assertThat(head.contentLength()).isEqualTo(10);
    }

    @Test
    void theSignedUrlDownloadsTheFileStraightFromTheBucketUntilItExpires() throws Exception {
        storage.put("2026/11/shot.png", bytes("png bytes"), "image/png");

        URI url = storage.signedUrl("2026/11/shot.png", Duration.ofMinutes(5)).orElseThrow();
        HttpResponse<byte[]> response = http.send(HttpRequest.newBuilder(url).build(), HttpResponse.BodyHandlers.ofByteArray());

        assertThat(url.getQuery()).contains("X-Amz-Expires=300").contains("X-Amz-Signature=");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("png bytes".getBytes(StandardCharsets.UTF_8));
        assertThat(response.headers().firstValue("Content-Type")).contains("image/png");

        HttpResponse<Void> unsigned = http.send(HttpRequest.newBuilder(URI.create(url.toString().split("\\?")[0])).build(),
                HttpResponse.BodyHandlers.discarding());
        assertThat(unsigned.statusCode()).isEqualTo(403);
    }

    @Test
    void theSignedUrlUsesThePublicEndpointWhenTheBrowserReachesTheBucketElsewhere() {
        URI publicEndpoint = URI.create("http://files.example.test:9000");
        S3EvidenceStorage behindDocker = new S3EvidenceStorage(client, RUSTFS.presigner(publicEndpoint), BUCKET, prefix, true);

        URI url = behindDocker.signedUrl("2026/11/shot.png", Duration.ofMinutes(5)).orElseThrow();

        assertThat(url.getHost()).isEqualTo("files.example.test");
        assertThat(url.getPath()).isEqualTo("/" + BUCKET + "/" + prefix + "/2026/11/shot.png");
    }

    @Test
    void withSignedUrlsOffTheApiStreamsTheFile() {
        S3EvidenceStorage streaming = new S3EvidenceStorage(client, RUSTFS.presigner(RUSTFS.endpoint()), BUCKET, prefix, false);

        assertThat(streaming.signedUrl("2026/11/shot.png", Duration.ofMinutes(5))).isEmpty();
    }

    @Test
    void theListingOnlySeesEvidenceKeysUnderThePrefix() {
        storage.put("2026/11/mine.png", bytes("x"), "image/png");
        client.putObject(request -> request.bucket(BUCKET).key(prefix + "/backups/db.dump"), RequestBody.fromString("not an evidence"));
        client.putObject(request -> request.bucket(BUCKET).key(prefix + "/readme.txt"), RequestBody.fromString("not an evidence"));
        client.putObject(request -> request.bucket(BUCKET).key("other-app/2026/11/theirs.png"), RequestBody.fromString("someone else's"));

        assertThat(keysStoredBefore(storage, Instant.now().plus(Duration.ofHours(1)))).containsExactly("2026/11/mine.png");
    }

    @Test
    void worksWithoutAPrefixToo() {
        String bucket = "prumo-root-" + UUID.randomUUID().toString().substring(0, 8);
        RUSTFS.createBucket(bucket);
        S3EvidenceStorage atRoot = new S3EvidenceStorage(client, RUSTFS.presigner(RUSTFS.endpoint()), bucket, "", true);

        atRoot.put("2026/11/root.png", new ByteArrayInputStream(new byte[]{1, 2}), "image/png");

        assertThat(client.headObject(request -> request.bucket(bucket).key("2026/11/root.png")).contentLength()).isEqualTo(2);
        assertThat(keysStoredBefore(atRoot, Instant.now().plus(Duration.ofHours(1)))).containsExactly("2026/11/root.png");
    }

    @Test
    void failsAtStartupWhenTheBucketIsMissingOrTheCredentialsAreWrong() {
        assertThatThrownBy(() -> new S3EvidenceStorage(client, RUSTFS.presigner(RUSTFS.endpoint()), "no-such-bucket", "", true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no-such-bucket");

        try (S3Client wrong = RUSTFS.client("wrong", "credentials")) {
            assertThatThrownBy(() -> new S3EvidenceStorage(wrong, RUSTFS.presigner(RUSTFS.endpoint()), BUCKET, "", true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Cannot reach the evidence bucket");
        }
    }
}
