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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The real-time channel and presence over a real socket (random port, a plain HTTP client reading the stream) through
 * the real security chain, async dispatch included: a member gets the snapshot first, a stranger gets 404, the others
 * hear who joins, views and leaves, a removed member's stream closes right away, presence expires without heartbeats
 * or after a closed tab's grace, and every stream closes when the token that opened it expires. A change on the board
 * reaches the other members as a versioned event stamped with the tab it came from.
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
    private static final Duration PRESENCE_TIMEOUT = Duration.ofSeconds(6);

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
        // short timings, so expiry happens within the test; keep-alives also reveal a closed client quickly
        registry.add("app.realtime.presence-timeout", () -> PRESENCE_TIMEOUT.toMillis() + "ms");
        registry.add("app.realtime.disconnect-grace", () -> "1s");
        registry.add("app.realtime.sweep-interval", () -> "300ms");
        registry.add("app.realtime.keep-alive-interval", () -> "500ms");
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

    private record Person(Account account, UUID tab, List<JsonNode> stories) {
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

        /** The next message of {@code type}, skipping others; null when it closed or timed out. */
        JsonNode next(JsonMapper json, String type, Duration timeout) throws InterruptedException {
            long deadline = System.nanoTime() + timeout.toNanos();
            while (true) {
                JsonNode message = next(json, Duration.ofNanos(Math.max(0, deadline - System.nanoTime())));
                if (message == null || message.get("type").asString().equals(type)) {
                    return message;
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

    @Test
    void theOthersHearWhoJoinsAndWhatTheyViewButNobodySeesThemselves() throws Exception {
        Account owner = account("Owner");
        Account ana = account("Ana");
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, ana, "VIEWER");
        Connection ownerStream = connect(owner, workspaceId, UUID.randomUUID());
        assertThat(ownerStream.next(json, "presence.snapshot", Duration.ofSeconds(5)).get("payload").get("members")).isEmpty();
        UUID anaTab = UUID.randomUUID();
        Connection anaStream = connect(ana, workspaceId, anaTab);
        anaStream.next(json, "presence.snapshot", Duration.ofSeconds(5));

        assertThat(heartbeat(ana, workspaceId, anaTab, "pru-1")).isEqualTo(204);

        JsonNode joined = ownerStream.next(json, "presence.joined", Duration.ofSeconds(5));
        assertThat(joined).isNotNull();
        assertThat(joined.get("payload").get("userId").asString()).isEqualTo(ana.id().toString());
        assertThat(joined.get("payload").get("name").asString()).isEqualTo("Ana");
        assertThat(joined.get("payload").get("viewing").get(0).asString()).isEqualTo("PRU-1");
        assertThat(joined.get("payload").has("email")).isFalse();
        assertThat(joined.get("payload").has("role")).isFalse();

        heartbeat(ana, workspaceId, UUID.randomUUID(), "PRU-2");
        JsonNode viewing = ownerStream.next(json, "presence.viewing", Duration.ofSeconds(5));
        assertThat(viewing.get("payload").get("viewing").toString()).isEqualTo("[\"PRU-1\",\"PRU-2\"]");

        heartbeat(owner, workspaceId, UUID.randomUUID(), null);
        assertThat(anaStream.next(json, "presence.joined", Duration.ofSeconds(5)).get("payload").get("userId").asString())
                .isEqualTo(owner.id().toString());

        Connection anaAgain = connect(ana, workspaceId, UUID.randomUUID());
        JsonNode snapshot = anaAgain.next(json, "presence.snapshot", Duration.ofSeconds(5));
        assertThat(snapshot.get("payload").get("members")).hasSize(1);
        assertThat(snapshot.get("payload").get("members").get(0).get("userId").asString()).isEqualTo(owner.id().toString());
    }

    @Test
    void someoneWithoutHeartbeatsLeavesAfterTheTimeout() throws Exception {
        Account owner = account("Owner");
        Account ana = account("Ana");
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, ana, "MEMBER");
        Connection ownerStream = connect(owner, workspaceId, UUID.randomUUID());
        heartbeat(ana, workspaceId, UUID.randomUUID(), null);
        assertThat(ownerStream.next(json, "presence.joined", Duration.ofSeconds(5))).isNotNull();

        JsonNode left = ownerStream.next(json, "presence.left", PRESENCE_TIMEOUT.plusSeconds(3));

        assertThat(left).isNotNull();
        assertThat(left.get("payload").get("userId").asString()).isEqualTo(ana.id().toString());
    }

    @Test
    void closingTheTabTakesThePersonOfflineAfterTheGraceNotTheTimeout() throws Exception {
        Account owner = account("Owner");
        Account ana = account("Ana");
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, ana, "MEMBER");
        Connection ownerStream = connect(owner, workspaceId, UUID.randomUUID());
        UUID anaTab = UUID.randomUUID();
        Connection anaStream = connect(ana, workspaceId, anaTab);
        anaStream.next(json, "presence.snapshot", Duration.ofSeconds(5));
        heartbeat(ana, workspaceId, anaTab, null);
        assertThat(ownerStream.next(json, "presence.joined", Duration.ofSeconds(5))).isNotNull();
        long closedAt = System.nanoTime();

        anaStream.body().close();

        assertThat(ownerStream.next(json, "presence.left", PRESENCE_TIMEOUT)).isNotNull();
        assertThat(Duration.ofNanos(System.nanoTime() - closedAt)).isLessThan(PRESENCE_TIMEOUT);
    }

    @Test
    void aRemovedMemberGoesOfflineForTheOthersAtOnce() throws Exception {
        Account owner = account("Owner");
        Account ana = account("Ana");
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, ana, "MEMBER");
        Connection ownerStream = connect(owner, workspaceId, UUID.randomUUID());
        heartbeat(ana, workspaceId, UUID.randomUUID(), null);
        assertThat(ownerStream.next(json, "presence.joined", Duration.ofSeconds(5))).isNotNull();

        http.send(HttpRequest.newBuilder(URI.create(base() + "/api/v1/workspaces/" + workspaceId + "/members/" + ana.id()))
                .header("Authorization", "Bearer " + owner.token()).DELETE().build(), HttpResponse.BodyHandlers.discarding());

        JsonNode left = ownerStream.next(json, "presence.left", Duration.ofSeconds(2));
        assertThat(left).isNotNull();
        assertThat(left.get("payload").get("userId").asString()).isEqualTo(ana.id().toString());
        assertThat(heartbeat(ana, workspaceId, UUID.randomUUID(), null)).isEqualTo(404);
    }

    @Test
    void aHeartbeatFromAStrangerOrMalformedIsRefused() throws Exception {
        Account owner = account("Owner");
        Account stranger = account("Eve");
        UUID workspaceId = workspaceOf(owner);

        assertThat(heartbeat(stranger, workspaceId, UUID.randomUUID(), null)).isEqualTo(404);
        assertThat(send(owner, workspaceId, "{\"sessionId\":\"tab\"}")).isEqualTo(400);
        assertThat(send(owner, workspaceId, "{\"sessionId\":\"" + UUID.randomUUID() + "\",\"storyKey\":\"<script>\"}")).isEqualTo(400);
    }

    @Test
    void aNewStoryReachesTheOtherMembersWithTheNextVersionAndTheTabItCameFrom() throws Exception {
        Account owner = account("Owner");
        Account ana = account("Ana");
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, ana, "MEMBER");
        Connection anaStream = connect(ana, workspaceId, UUID.randomUUID());
        anaStream.next(json, "presence.snapshot", Duration.ofSeconds(5));
        JsonNode before = board(owner, workspaceId).get("sync");
        UUID ownerTab = UUID.randomUUID();

        HttpResponse<String> created = http.send(HttpRequest.newBuilder(URI.create(base() + "/api/v1/workspaces/" + workspaceId + "/stories"))
                .header("Authorization", "Bearer " + owner.token())
                .header("Content-Type", "application/json")
                .header(RequestOrigin.HEADER, ownerTab.toString())
                .POST(HttpRequest.BodyPublishers.ofString("{\"title\":\"Live\"}")).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);

        JsonNode event = anaStream.next(json, "story.created", Duration.ofSeconds(5));
        assertThat(event).isNotNull();
        assertThat(event.get("epoch").asString()).isEqualTo(before.get("epoch").asString());
        assertThat(event.get("version").asLong()).isEqualTo(before.get("version").asLong() + 1);
        assertThat(event.get("origin").asString()).isEqualTo(ownerTab.toString());
        assertThat(event.get("actor").get("userId").asString()).isEqualTo(owner.id().toString());
        assertThat(event.get("actor").get("source").asString()).isEqualTo("USER");
        assertThat(event.get("payload").get("key").asString()).isEqualTo(json.readTree(created.body()).get("key").asString());
        assertThat(event.toString()).doesNotContain("@test.dev");
        assertThat(board(owner, workspaceId).get("sync").get("version").asLong()).isEqualTo(event.get("version").asLong());
    }

    @Test
    void aTabThatComesBackGetsWhatItMissedOrIsToldToResync() throws Exception {
        Account owner = account("Owner");
        UUID workspaceId = workspaceOf(owner);
        JsonNode before = board(owner, workspaceId).get("sync");
        String epoch = before.get("epoch").asString();
        long version = before.get("version").asLong();
        for (String title : List.of("One", "Two")) {
            HttpResponse<String> created = http.send(HttpRequest.newBuilder(URI.create(base() + "/api/v1/workspaces/" + workspaceId + "/stories"))
                    .header("Authorization", "Bearer " + owner.token())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"title\":\"" + title + "\"}")).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(created.statusCode()).isEqualTo(201);
        }

        Connection back = connect(owner, workspaceId, UUID.randomUUID(), "&epoch=" + epoch + "&since=" + version);
        assertThat(back.next(json, Duration.ofSeconds(5)).get("type").asString()).isEqualTo("presence.snapshot");
        JsonNode sync = back.next(json, Duration.ofSeconds(5));
        assertThat(sync.get("type").asString()).isEqualTo("workspace.sync");
        assertThat(sync.get("payload").get("resync").asBoolean()).isFalse();
        assertThat(sync.get("payload").get("replayed").asInt()).isEqualTo(2);
        assertThat(back.next(json, Duration.ofSeconds(5)).get("version").asLong()).isEqualTo(version + 1);
        assertThat(back.next(json, Duration.ofSeconds(5)).get("version").asLong()).isEqualTo(version + 2);

        Connection restarted = connect(owner, workspaceId, UUID.randomUUID(), "&epoch=" + UUID.randomUUID() + "&since=" + version);
        JsonNode resync = restarted.next(json, "workspace.sync", Duration.ofSeconds(5));
        assertThat(resync.get("payload").get("resync").asBoolean()).isTrue();
        assertThat(resync.get("payload").get("version").asLong()).isEqualTo(version + 2);

        assertThat(connect(owner, workspaceId, UUID.randomUUID(), "&epoch=x&since=1").status()).isEqualTo(400);
    }

    @Test
    void twoClientsMovingAtOnceSeeTheSameOrderedVersionsAndEndWithTheDatabasesOrder() throws Exception {
        Account ana = account("Ana");
        Account bia = account("Bia");
        UUID workspaceId = workspaceOf(ana);
        join(workspaceId, bia, "MEMBER");
        UUID anaTab = UUID.randomUUID();
        UUID biaTab = UUID.randomUUID();
        JsonNode start = board(ana, workspaceId);
        UUID firstColumn = UUID.fromString(start.get("columns").get(0).get("id").asString());
        UUID secondColumn = UUID.fromString(start.get("columns").get(1).get("id").asString());

        List<JsonNode> anas = new ArrayList<>();
        List<JsonNode> bias = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            anas.add(createStory(ana, workspaceId, anaTab, "Ana " + i));
            bias.add(createStory(bia, workspaceId, biaTab, "Bia " + i));
        }
        Connection anaStream = connect(ana, workspaceId, anaTab);
        Connection biaStream = connect(bia, workspaceId, biaTab);
        anaStream.next(json, "workspace.sync", Duration.ofSeconds(5));
        biaStream.next(json, "workspace.sync", Duration.ofSeconds(5));
        long before = board(ana, workspaceId).get("sync").get("version").asLong();

        // each person moves their own stories, back and forth between the columns, at the same time
        // the token lives only a few seconds in this test, so the whole run has to be short
        int rounds = 3;
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService people = Executors.newFixedThreadPool(2);
        List<Future<?>> done = new ArrayList<>();
        for (Person who : List.of(new Person(ana, anaTab, anas), new Person(bia, biaTab, bias))) {
            done.add(people.submit(() -> {
                go.await();
                for (int round = 0; round < rounds; round++) {
                    for (JsonNode story : who.stories()) {
                        move(who.account(), workspaceId, who.tab(), story.get("key").asString(), round % 2 == 0 ? secondColumn : firstColumn);
                    }
                }
                return null;
            }));
        }
        go.countDown();
        for (Future<?> future : done) {
            future.get(60, TimeUnit.SECONDS);
        }
        people.shutdown();

        int expected = 2 * 3 * rounds;
        List<JsonNode> seenByAna = moves(anaStream, expected);
        List<JsonNode> seenByBia = moves(biaStream, expected);

        // the same events, in the same order, one version after the other
        assertThat(seenByAna).hasSize(expected);
        assertThat(seenByBia).isEqualTo(seenByAna);
        for (int index = 0; index < expected; index++) {
            assertThat(seenByAna.get(index).get("version").asLong()).isEqualTo(before + index + 1);
        }

        // each event says which tab made it
        List<String> anaKeys = anas.stream().map(story -> story.get("key").asString()).toList();
        for (JsonNode event : seenByAna) {
            boolean hers = anaKeys.contains(event.get("payload").get("key").asString());
            assertThat(event.get("origin").asString()).isEqualTo((hers ? anaTab : biaTab).toString());
            assertThat(event.get("actor").get("userId").asString()).isEqualTo((hers ? ana : bia).id().toString());
        }

        // applying the events the way the board does ends where the database is
        JsonNode end = board(ana, workspaceId);
        Map<UUID, List<String>> byColumn = new HashMap<>();
        for (JsonNode story : start.get("stories")) {
            byColumn.computeIfAbsent(UUID.fromString(story.get("columnId").asString()), id -> new ArrayList<>()).add(story.get("id").asString());
        }
        for (JsonNode story : Stream.concat(anas.stream(), bias.stream()).toList()) {
            byColumn.computeIfAbsent(UUID.fromString(story.get("columnId").asString()), id -> new ArrayList<>()).add(story.get("id").asString());
        }
        for (JsonNode event : seenByAna) {
            JsonNode moved = event.get("payload");
            String id = moved.get("storyId").asString();
            byColumn.values().forEach(column -> column.remove(id));
            List<String> target = byColumn.computeIfAbsent(UUID.fromString(moved.get("columnId").asString()), column -> new ArrayList<>());
            int above = moved.get("afterStoryId").isNull() ? -1 : target.indexOf(moved.get("afterStoryId").asString());
            target.add(moved.get("afterStoryId").isNull() ? 0 : above < 0 ? target.size() : above + 1, id);
        }
        Map<UUID, List<String>> inDatabase = new HashMap<>();
        for (JsonNode story : end.get("stories")) {
            inDatabase.computeIfAbsent(UUID.fromString(story.get("columnId").asString()), id -> new ArrayList<>()).add(story.get("id").asString());
        }
        byColumn.values().removeIf(List::isEmpty);
        assertThat(byColumn).isEqualTo(inDatabase);
        assertThat(end.get("sync").get("version").asLong()).isEqualTo(before + expected);
    }

    @Test
    void aRemovedMemberGetsNoMoreEventsAndCannotReconnect() throws Exception {
        Account owner = account("Owner");
        Account member = account("Member");
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, member, "MEMBER");
        Connection stream = connect(member, workspaceId, UUID.randomUUID());
        stream.next(json, "workspace.sync", Duration.ofSeconds(5));
        long version = board(owner, workspaceId).get("sync").get("version").asLong();

        HttpResponse<Void> removed = http.send(HttpRequest.newBuilder(URI.create(base() + "/api/v1/workspaces/" + workspaceId
                        + "/members/" + member.id()))
                .header("Authorization", "Bearer " + owner.token()).DELETE().build(), HttpResponse.BodyHandlers.discarding());
        assertThat(removed.statusCode()).isEqualTo(204);
        assertThat(stream.closesWithin(Duration.ofSeconds(3))).isTrue();
        createStory(owner, workspaceId, UUID.randomUUID(), "After they left");

        // nothing about the story reached the stream that closed, and a new one is refused even with a position
        assertThat(stream.lines().stream().filter(line -> line.contains("After they left") || line.contains("story.created"))).isEmpty();
        assertThat(connect(member, workspaceId, UUID.randomUUID(), "&epoch=" + UUID.randomUUID() + "&since=" + version).status()).isEqualTo(404);
    }

    private JsonNode createStory(Account account, UUID workspaceId, UUID tab, String title) throws Exception {
        HttpResponse<String> created = http.send(HttpRequest.newBuilder(URI.create(base() + "/api/v1/workspaces/" + workspaceId + "/stories"))
                .header("Authorization", "Bearer " + account.token())
                .header("Content-Type", "application/json")
                .header(RequestOrigin.HEADER, tab.toString())
                .POST(HttpRequest.BodyPublishers.ofString("{\"title\":\"" + title + "\"}")).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        return json.readTree(created.body());
    }

    private void move(Account account, UUID workspaceId, UUID tab, String key, UUID columnId) throws Exception {
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(URI.create(base() + "/api/v1/workspaces/" + workspaceId + "/stories/" + key + "/move"))
                .header("Authorization", "Bearer " + account.token())
                .header("Content-Type", "application/json")
                .header(RequestOrigin.HEADER, tab.toString())
                .PUT(HttpRequest.BodyPublishers.ofString("{\"columnId\":\"" + columnId + "\"}")).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    /** The next {@code count} {@code story.moved} events on the stream, whole, ignoring other messages. */
    private List<JsonNode> moves(Connection stream, int count) throws Exception {
        List<JsonNode> events = new ArrayList<>();
        while (events.size() < count) {
            JsonNode next = stream.next(json, Duration.ofSeconds(10));
            assertThat(next).as("event %s of %s", events.size() + 1, count).isNotNull();
            if (next.get("type").asString().equals("story.moved")) {
                events.add(next);
            }
        }
        return events;
    }

    private int heartbeat(Account account, UUID workspaceId, UUID tab, String storyKey) throws Exception {
        return send(account, workspaceId, "{\"sessionId\":\"" + tab + "\",\"storyKey\":" + (storyKey == null ? "null" : "\"" + storyKey + "\"") + "}");
    }

    private int send(Account account, UUID workspaceId, String body) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create(base() + "/api/v1/workspaces/" + workspaceId + "/presence/heartbeat"))
                .header("Authorization", "Bearer " + account.token())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    private JsonNode board(Account account, UUID workspaceId) throws Exception {
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(URI.create(base() + "/api/v1/workspaces/" + workspaceId + "/board"))
                .header("Authorization", "Bearer " + account.token()).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        return json.readTree(response.body());
    }

    private Connection connect(Account account, UUID workspaceId, UUID sessionId) throws Exception {
        return connect(account, workspaceId, sessionId, "");
    }

    private Connection connect(Account account, UUID workspaceId, UUID sessionId, String query) throws Exception {
        HttpResponse<Stream<String>> response = http.send(HttpRequest.newBuilder(URI.create(uri(workspaceId, sessionId) + query))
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
        return account("U");
    }

    private Account account(String name) throws Exception {
        String email = UUID.randomUUID() + "@test.dev";
        JsonNode user = post("/api/v1/auth/register", null,
                "{\"name\":\"" + name + "\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}");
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
