package io.github.arthursouto.prumo.infrastructure.adapter.in.web.evidence;

import io.github.arthursouto.prumo.infrastructure.adapter.out.storage.RustFs;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Evidences with the s3 driver, from the HTTP request to an S3 compatible bucket: the upload lands in the bucket under
 * the prefix, the download is a redirect to a presigned URL that serves the file, and removing the story removes it.
 */
@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class S3EvidenceIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @Container
    static final RustFs RUSTFS = new RustFs();

    private static final String BUCKET = "prumo-evidencias";
    private static final String PREFIX = "evidencias";
    private static final byte[] PNG = png();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        RUSTFS.start();
        RUSTFS.createBucket(BUCKET);
        Path keys = writeKeyPair();
        registry.add("app.security.jwt.private-key", () -> "file:" + keys.resolve("private.pem"));
        registry.add("app.security.jwt.public-key", () -> "file:" + keys.resolve("public.pem"));
        registry.add("spring.security.oauth2.client.registration.github.client-id", () -> "test-client");
        registry.add("spring.security.oauth2.client.registration.github.client-secret", () -> "test-secret");
        registry.add("app.github.polling.enabled", () -> "false");
        registry.add("app.sprints.snapshots.enabled", () -> "false");
        registry.add("app.storage.cleanup.enabled", () -> "false");
        registry.add("app.storage.driver", () -> "s3");
        registry.add("app.storage.s3.endpoint", () -> RUSTFS.endpoint().toString());
        registry.add("app.storage.s3.bucket", () -> BUCKET);
        registry.add("app.storage.s3.prefix", () -> PREFIX);
        registry.add("app.storage.s3.access-key-id", () -> RustFs.ACCESS_KEY);
        registry.add("app.storage.s3.secret-access-key", () -> RustFs.SECRET_KEY);
        registry.add("app.storage.s3.path-style", () -> "true");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient http = HttpClient.newHttpClient();

    private static byte[] png() {
        byte[] bytes = new byte[200];
        byte[] magic = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R'};
        System.arraycopy(magic, 0, bytes, 0, magic.length);
        return bytes;
    }

    private static Path writeKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            Path dir = Files.createTempDirectory("prumo-jwt");
            dir.toFile().deleteOnExit();
            Files.writeString(dir.resolve("private.pem"), pem("PRIVATE KEY", pair.getPrivate().getEncoded()));
            Files.writeString(dir.resolve("public.pem"), pem("PUBLIC KEY", pair.getPublic().getEncoded()));
            return dir;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static String pem(String type, byte[] der) {
        return "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(der)
                + "\n-----END " + type + "-----\n";
    }

    private JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString());
    }

    private static <T extends AbstractMockHttpServletRequestBuilder<?>> T as(String token, T request) {
        request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        return request;
    }

    private String token() throws Exception {
        String email = UUID.randomUUID() + "@test.dev";
        String credentials = "{\"email\":\"" + email + "\",\"password\":\"s3cret-pass\"}";
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"U\"," + credentials.substring(1)))
                .andExpect(status().isCreated());

        return body(mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(credentials))
                .andExpect(status().isOk())
                .andReturn()).get("access_token").asString();
    }

    @Test
    void anEvidenceLivesInTheBucketIsDownloadedThroughAPresignedUrlAndGoesWithItsStory() throws Exception {
        String token = token();
        String workspaceId = body(mockMvc.perform(as(token, post("/api/v1/workspaces")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Team\"}"))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asString();
        String story = "/api/v1/workspaces/" + workspaceId + "/stories/" + body(mockMvc.perform(as(token,
                        post("/api/v1/workspaces/" + workspaceId + "/stories")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Login\",\"acceptanceCriteria\":[]}"))
                .andExpect(status().isCreated())
                .andReturn()).get("key").asString();

        JsonNode evidence = body(mockMvc.perform(as(token, multipart(story + "/evidences")
                        .file(new MockMultipartFile("file", "print.png", "image/png", PNG))))
                .andExpect(status().isCreated())
                .andReturn());
        String key = jdbc.queryForObject("SELECT storage_key FROM story_evidences WHERE id = ?", String.class,
                UUID.fromString(evidence.get("id").asString()));

        try (S3Client bucket = RUSTFS.client()) {
            assertThat(bucket.getObjectAsBytes(request -> request.bucket(BUCKET).key(PREFIX + "/" + key)).asByteArray()).isEqualTo(PNG);

            String location = mockMvc.perform(as(token, get("/api/v1/workspaces/" + workspaceId + "/evidences/"
                            + evidence.get("id").asString() + "/content")))
                    .andExpect(status().isFound())
                    .andReturn().getResponse().getHeader(HttpHeaders.LOCATION);
            HttpResponse<byte[]> download = http.send(HttpRequest.newBuilder(URI.create(location)).build(), HttpResponse.BodyHandlers.ofByteArray());

            assertThat(location).startsWith(RUSTFS.endpoint() + "/" + BUCKET + "/" + PREFIX + "/").contains("X-Amz-Signature=");
            assertThat(download.statusCode()).isEqualTo(200);
            assertThat(download.body()).isEqualTo(PNG);
            assertThat(download.headers().firstValue("Content-Type")).contains("image/png");

            mockMvc.perform(as(token, delete(story))).andExpect(status().isNoContent());

            assertThatThrownBy(() -> bucket.headObject(request -> request.bucket(BUCKET).key(PREFIX + "/" + key)))
                    .isInstanceOf(NoSuchKeyException.class);
        }
    }
}
