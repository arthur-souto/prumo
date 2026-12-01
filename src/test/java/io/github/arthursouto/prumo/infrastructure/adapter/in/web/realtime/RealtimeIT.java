package io.github.arthursouto.prumo.infrastructure.adapter.in.web.realtime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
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
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The real-time channel over a real socket (random port, a plain HTTP client reading the stream) through the real
 * security chain, async dispatch included: a member gets the snapshot first, a stranger gets 404, a removed member's
 * stream closes right away and every stream closes when the token that opened it expires.
 */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RealtimeIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static final String PASSWORD = "s3cret-pass";
    private static final String CLOSED = "\u0000closed";
    /** Short enough to watch a stream close at the token's expiry. */
    private static final Duration TOKEN_TTL = Duration.ofSeconds(8);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        Path keys = writeKeyPair();
        registry.add("app.security.jwt.private-key", () -> "file:" + keys.resolve("private.pem"));
        registry.add("app.security.jwt.public-key", () -> "file:" + keys.resolve("public.pem"));
        registry.add("app.security.jwt.access-token-ttl", () -> TOKEN_TTL.toSeconds() + "s");
        registry.add("spring.security.oauth2.client.registration.github.client-id", () -> "test-client");
        registry.add("spring.security.oauth2.client.registration.github.client-secret", () -> "test-secret");
        registry.add("app.github.polling.enabled", () -> "false");
        registry.add("app.sprints.snapshots.enabled", () -> "false");
        registry.add("app.storage.cleanup.enabled", () -> "false");
        registry.add("app.storage.webp.convert-stored", () -> "false");
        registry.add("app.storage.root", () -> temporaryFolder("prumo-realtime").toString());
    }

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SseEmitterRegistry registry;

    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient http = HttpClient.newHttpClient();
    private final List<Connection> connections = new ArrayList<>();

    private record Account(UUID id, String token) {
    }

    /** An open stream: its lines arrive in {@code lines}, and {@link #CLOSED} once the server ends it. */
    private record Connection(int status, BlockingQueue<String> lines, Stream<String> body) {

        /** The next {@code data:} message, skipping keep-alive comments and blank lines; null when it closed or timed out. */
        JsonNode next(JsonMapper json, Duration timeout) throws InterruptedException {
            long deadline = System.nanoTime() + timeout.toNanos();
            while (true) {
                String line = lines.poll(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
                if (line == null || line.equals(CLOSED)) {
                    return null;
                }
                if (line.startsWith("data:")) {
                    return json.readTree(line.substring("data:".length()));
                }
            }
        }

        boolean closesWithin(Duration timeout) throws InterruptedException {
            long deadline = System.nanoTime() + timeout.toNanos();
            while (true) {
                String line = lines.poll(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
                if (line == null) {
                    return false;
                }
                if (line.equals(CLOSED)) {
                    return true;
                }
            }
        }
    }

    @AfterEach
    void closeConnections() {
        connections.forEach(connection -> {
            if (connection.body() != null) {
                connection.body().close();
            }
        });
    }

    @Test
    void aMemberGetsTheSnapshotFirst() throws Exception {
        Account owner = account();
        UUID workspaceId = workspaceOf(owner);

        Connection connection = connect(owner, workspaceId, UUID.randomUUID());

        assertThat(connection.status()).isEqualTo(200);
        JsonNode first = connection.next(json, Duration.ofSeconds(5));
        assertThat(first).isNotNull();
        assertThat(first.get("type").asString()).isEqualTo("presence.snapshot");
        assertThat(first.get("payload").get("members").isArray()).isTrue();
    }

    @Test
    void aStrangerGets404AndNoStream() throws Exception {
        Account owner = account();
        Account stranger = account();
        UUID workspaceId = workspaceOf(owner);
        int before = registry.size();

        Connection connection = connect(stranger, workspaceId, UUID.randomUUID());

        assertThat(connection.status()).isEqualTo(404);
        assertThat(registry.size()).isEqualTo(before);
    }

    @Test
    void withoutATokenItIs401() throws Exception {
        Account owner = account();
        UUID workspaceId = workspaceOf(owner);

        HttpResponse<Void> response = http.send(HttpRequest.newBuilder(uri(workspaceId, UUID.randomUUID()))
                .header("Accept", "text/event-stream").build(), HttpResponse.BodyHandlers.discarding());

        assertThat(response.statusCode()).isEqualTo(401);
    }

    @Test
    void aRemovedMembersStreamClosesRightAway() throws Exception {
        Account owner = account();
        Account member = account();
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, member, "MEMBER");
        Connection connection = connect(member, workspaceId, UUID.randomUUID());
        assertThat(connection.next(json, Duration.ofSeconds(5))).isNotNull();

        HttpResponse<Void> removed = http.send(HttpRequest.newBuilder(URI.create(base() + "/api/v1/workspaces/" + workspaceId
                        + "/members/" + member.id()))
                .header("Authorization", "Bearer " + owner.token()).DELETE().build(), HttpResponse.BodyHandlers.discarding());

        assertThat(removed.statusCode()).isEqualTo(204);
        assertThat(connection.closesWithin(Duration.ofSeconds(3))).isTrue();
        assertThat(connect(member, workspaceId, UUID.randomUUID()).status()).isEqualTo(404);
    }

    @Test
    void theSameTabReconnectingReplacesItsStream() throws Exception {
        Account owner = account();
        UUID workspaceId = workspaceOf(owner);
        UUID tab = UUID.randomUUID();
        Connection first = connect(owner, workspaceId, tab);
        assertThat(first.next(json, Duration.ofSeconds(5))).isNotNull();

        Connection second = connect(owner, workspaceId, tab);

        assertThat(second.next(json, Duration.ofSeconds(5))).isNotNull();
        assertThat(first.closesWithin(Duration.ofSeconds(3))).isTrue();
    }

    @Test
    void theStreamClosesWhenTheTokenExpires() throws Exception {
        Account owner = account();
        UUID workspaceId = workspaceOf(owner);
        Connection connection = connect(owner, workspaceId, UUID.randomUUID());
        assertThat(connection.next(json, Duration.ofSeconds(5))).isNotNull();

        assertThat(connection.closesWithin(TOKEN_TTL.plusSeconds(5))).isTrue();
    }

    private Connection connect(Account account, UUID workspaceId, UUID sessionId) throws Exception {
        HttpResponse<Stream<String>> response = http.send(HttpRequest.newBuilder(uri(workspaceId, sessionId))
                .header("Authorization", "Bearer " + account.token())
                .header("Accept", "text/event-stream")
                .build(), HttpResponse.BodyHandlers.ofLines());
        BlockingQueue<String> lines = new LinkedBlockingQueue<>();
        Connection connection = new Connection(response.statusCode(), lines, response.body());
        connections.add(connection);
        Thread.ofVirtual().start(() -> {
            try (Stream<String> body = response.body()) {
                body.forEach(lines::add);
            } catch (UncheckedIOException closedByTest) {
                // the test closed the connection
            } finally {
                lines.add(CLOSED);
            }
        });
        return connection;
    }

    private URI uri(UUID workspaceId, UUID sessionId) {
        return URI.create(base() + "/api/v1/workspaces/" + workspaceId + "/realtime?sessionId=" + sessionId);
    }

    private String base() {
        return "http://localhost:" + port;
    }

    private JsonNode post(String path, String token, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base() + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(path + ": " + response.body()).isBetween(200, 299);
        return json.readTree(response.body());
    }

    private Account account() throws Exception {
        String email = UUID.randomUUID() + "@test.dev";
        JsonNode user = post("/api/v1/auth/register", null,
                "{\"name\":\"U\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}");
        JsonNode tokens = post("/api/v1/auth/login", null, "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}");
        return new Account(UUID.fromString(user.get("id").asString()), tokens.get("access_token").asString());
    }

    private UUID workspaceOf(Account owner) throws Exception {
        return UUID.fromString(post("/api/v1/workspaces", owner.token(), "{\"name\":\"Team\"}").get("id").asString());
    }

    private void join(UUID workspaceId, Account account, String role) {
        jdbc.update("INSERT INTO workspace_members (id, workspace_id, user_id, role, created_at) VALUES (?, ?, ?, ?, now())",
                UUID.randomUUID(), workspaceId, account.id(), role);
    }

    private static Path temporaryFolder(String prefix) {
        try {
            Path folder = Files.createTempDirectory(prefix);
            folder.toFile().deleteOnExit();
            return folder;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static Path writeKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            Path dir = temporaryFolder("prumo-jwt");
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
}
