package io.github.arthursouto.prumo.infrastructure.adapter.in.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Saving from an outdated copy of a story, from the HTTP request down to PostgreSQL: the version starts at 0 and grows
 * with every write to the story (an edit, a move), an edit from the version the form saw is applied, an edit from an
 * older one answers 409 with the story as it is now and writes nothing, and an edit without a version is a 400.
 */
@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class StoryVersionIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static final String PASSWORD = "s3cret-pass";

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        Path keys = writeKeyPair();
        registry.add("app.security.jwt.private-key", () -> "file:" + keys.resolve("private.pem"));
        registry.add("app.security.jwt.public-key", () -> "file:" + keys.resolve("public.pem"));
        registry.add("app.oauth.github.client-id", () -> "test-client");
        registry.add("app.oauth.github.client-secret", () -> "test-secret");
        registry.add("app.github.polling.enabled", () -> "false");
        registry.add("app.sprints.snapshots.enabled", () -> "false");
        registry.add("app.storage.cleanup.enabled", () -> "false");
        registry.add("app.storage.webp.convert-stored", () -> "false");
        registry.add("app.storage.root", () -> temporaryFolder("prumo-story-version").toString());
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final JsonMapper json = JsonMapper.builder().build();

    private record Account(UUID id, String email, String token) {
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

    private JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString());
    }

    private Account account() throws Exception {
        String email = UUID.randomUUID() + "@test.dev";
        JsonNode user = body(mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"U\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isCreated())
                .andReturn());
        JsonNode tokens = body(mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn());

        return new Account(UUID.fromString(user.get("id").asString()), email, tokens.get("access_token").asString());
    }

    private static <T extends AbstractMockHttpServletRequestBuilder<?>> T as(Account account, T request) {
        request.header(HttpHeaders.AUTHORIZATION, "Bearer " + account.token());
        return request;
    }

    private UUID workspaceOf(Account owner) throws Exception {
        JsonNode workspace = body(mockMvc.perform(as(owner, post("/api/v1/workspaces")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Team\"}"))
                .andExpect(status().isCreated())
                .andReturn());

        return UUID.fromString(workspace.get("id").asString());
    }

    private void join(UUID workspaceId, Account account, String role) {
        jdbc.update("INSERT INTO workspace_members (id, workspace_id, user_id, role, created_at) VALUES (?, ?, ?, ?, now())",
                UUID.randomUUID(), workspaceId, account.id(), role);
    }

    private String base(UUID workspaceId) {
        return "/api/v1/workspaces/" + workspaceId;
    }

    private int history(UUID workspaceId) {
        return jdbc.queryForObject("SELECT count(*) FROM workspace_activity WHERE workspace_id = ?", Integer.class, workspaceId);
    }

    private JsonNode createStory(Account owner, UUID workspaceId, String title) throws Exception {
        return body(mockMvc.perform(as(owner, post(base(workspaceId) + "/stories")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"labels\":[\"api\"]}"))
                .andExpect(status().isCreated())
                .andReturn());
    }

    private MvcResult edit(Account who, UUID workspaceId, String key, String body) throws Exception {
        return mockMvc.perform(as(who, put(base(workspaceId) + "/stories/" + key)).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
    }

    @Test
    void theVersionGrowsWithEveryWriteAndAnEditFromAnOldOneIsRefusedWithoutWritingAnything() throws Exception {
        Account ana = account();
        Account bia = account();
        UUID workspaceId = workspaceOf(ana);
        join(workspaceId, bia, "MEMBER");
        JsonNode created = createStory(ana, workspaceId, "First");
        String key = created.get("key").asString();
        assertThat(created.get("version").asLong()).isZero();

        // both open the story at version 0; Bia edits it, then moves it
        MvcResult biaEdit = edit(bia, workspaceId, key, "{\"title\":\"By Bia\",\"labels\":[\"api\"],\"version\":0}");
        assertThat(biaEdit.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(biaEdit).get("version").asLong()).isEqualTo(1L);
        JsonNode board = body(mockMvc.perform(as(bia, get(base(workspaceId) + "/board"))).andExpect(status().isOk()).andReturn());
        String doing = board.get("columns").get(1).get("id").asString();
        mockMvc.perform(as(bia, put(base(workspaceId) + "/stories/" + key + "/move")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"columnId\":\"" + doing + "\"}")).andExpect(status().isOk());
        JsonNode now = body(mockMvc.perform(as(ana, get(base(workspaceId) + "/stories/" + key))).andExpect(status().isOk()).andReturn());
        assertThat(now.get("version").asLong()).isEqualTo(2L);

        // Ana still has version 0 (and then 1, which a move has made old too)
        for (long stale : new long[] {0, 1}) {
            MvcResult refused = edit(ana, workspaceId, key, "{\"title\":\"By Ana\",\"labels\":[\"web\"],\"version\":" + stale + "}");
            JsonNode problem = body(refused);
            assertThat(refused.getResponse().getStatus()).isEqualTo(409);
            assertThat(refused.getResponse().getContentType()).contains("application/problem+json");
            assertThat(problem.get("code").asString()).isEqualTo("STORY_VERSION_CONFLICT");
            assertThat(problem.get("currentVersion").asLong()).isEqualTo(2L);
            assertThat(problem.get("current").get("title").asString()).isEqualTo("By Bia");
            assertThat(problem.get("current").get("columnId").asString()).isEqualTo(doing);
            assertThat(problem.get("conflicts").isArray()).isTrue();
            assertThat(problem.get("conflicts").size()).isZero();
            assertThat(refused.getResponse().getContentAsString()).doesNotContain("@test.dev");
        }
        assertThat(jdbc.queryForObject("SELECT title FROM user_stories WHERE story_key = ? AND workspace_id = ?", String.class, key, workspaceId))
                .isEqualTo("By Bia");
        assertThat(jdbc.queryForList("SELECT label FROM story_labels WHERE story_id = ?", String.class, UUID.fromString(created.get("id").asString())))
                .containsExactly("api");

        // reading the story again and editing from its version works
        MvcResult retried = edit(ana, workspaceId, key, "{\"title\":\"By Ana\",\"labels\":[\"api\",\"web\"],\"version\":2}");
        assertThat(retried.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(retried).get("version").asLong()).isEqualTo(3L);
    }

    @Test
    void twoPeopleEditingDifferentFieldsBothKeepTheirChangesAndTheSameFieldIsRefusedWithTheDifferences() throws Exception {
        Account ana = account();
        Account bia = account();
        UUID workspaceId = workspaceOf(ana);
        join(workspaceId, bia, "MEMBER");
        JsonNode created = createStory(ana, workspaceId, "Original");
        String key = created.get("key").asString();
        String base = "{\"title\":\"Original\",\"description\":null,\"priority\":\"MEDIUM\",\"storyPoints\":null,"
                + "\"labels\":[\"api\"],\"acceptanceCriteria\":[]}";

        // both open version 0; Bia changes the priority and saves first
        assertThat(edit(bia, workspaceId, key, "{\"title\":\"Original\",\"priority\":\"HIGH\",\"labels\":[\"api\"],\"version\":0}")
                .getResponse().getStatus()).isEqualTo(200);

        // Ana changes the title and the description from version 0: merged
        MvcResult merged = edit(ana, workspaceId, key,
                "{\"title\":\"Ana's title\",\"description\":\"Ana's text\",\"priority\":\"MEDIUM\",\"labels\":[\"api\"],\"version\":0,\"base\":" + base + "}");
        JsonNode story = body(merged);
        assertThat(merged.getResponse().getStatus()).isEqualTo(200);
        assertThat(story.get("title").asString()).isEqualTo("Ana's title");
        assertThat(story.get("description").asString()).isEqualTo("Ana's text");
        assertThat(story.get("priority").asString()).isEqualTo("HIGH");
        assertThat(story.get("version").asLong()).isEqualTo(2L);

        // Bia, still on version 1, also changes the title: conflict listing only that field, nothing written
        String baseAfterBia = base.replace("MEDIUM", "HIGH");
        MvcResult refused = edit(bia, workspaceId, key,
                "{\"title\":\"Bia's title\",\"priority\":\"HIGH\",\"labels\":[\"api\"],\"version\":1,\"base\":" + baseAfterBia + "}");
        JsonNode problem = body(refused);
        assertThat(refused.getResponse().getStatus()).isEqualTo(409);
        assertThat(problem.get("code").asString()).isEqualTo("STORY_VERSION_CONFLICT");
        assertThat(problem.get("conflicts").size()).isEqualTo(1);
        assertThat(problem.get("conflicts").get(0).get("field").asString()).isEqualTo("title");
        assertThat(problem.get("conflicts").get(0).get("base").asString()).isEqualTo("Original");
        assertThat(problem.get("conflicts").get(0).get("current").asString()).isEqualTo("Ana's title");
        assertThat(problem.get("conflicts").get(0).get("mine").asString()).isEqualTo("Bia's title");
        assertThat(problem.get("current").get("version").asLong()).isEqualTo(2L);
        assertThat(jdbc.queryForObject("SELECT title FROM user_stories WHERE story_key = ? AND workspace_id = ?", String.class, key, workspaceId))
                .isEqualTo("Ana's title");

        // the history has only the fields each edit really changed, and a new title keeps the old one
        UUID storyId = UUID.fromString(created.get("id").asString());
        assertThat(jdbc.queryForList("SELECT to_value FROM story_activity WHERE story_id = ? AND type = 'STORY_UPDATED' ORDER BY created_at",
                String.class, storyId))
                .containsExactly("priority", "description");
        assertThat(jdbc.queryForList("SELECT from_value || ' -> ' || to_value FROM story_activity WHERE story_id = ? AND type = 'STORY_RENAMED'",
                String.class, storyId))
                .containsExactly("Original -> Ana's title");
    }

    /** Both edits start from version 0 at the same instant; whatever the order, the outcome must be the same. */
    private MvcResult[] concurrently(Account first, String firstBody, Account second, String secondBody, UUID workspaceId, String key) throws Exception {
        java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Future<MvcResult> a = pool.submit(() -> { go.await(); return edit(first, workspaceId, key, firstBody); });
            java.util.concurrent.Future<MvcResult> b = pool.submit(() -> { go.await(); return edit(second, workspaceId, key, secondBody); });
            go.countDown();
            return new MvcResult[] {a.get(30, java.util.concurrent.TimeUnit.SECONDS), b.get(30, java.util.concurrent.TimeUnit.SECONDS)};
        } finally {
            pool.shutdownNow();
        }
    }

    private static final String BASE = "{\"title\":\"Original\",\"description\":null,\"priority\":\"MEDIUM\",\"storyPoints\":null,"
            + "\"labels\":[\"api\"],\"acceptanceCriteria\":[]}";

    @Test
    void twoEditsOfDifferentFieldsAtTheSameInstantBothSurvive() throws Exception {
        Account ana = account();
        Account bia = account();
        UUID workspaceId = workspaceOf(ana);
        join(workspaceId, bia, "MEMBER");
        String key = createStory(ana, workspaceId, "Original").get("key").asString();

        for (int round = 0; round < 5; round++) {
            String title = "Title " + round;
            String text = "Text " + round;
            long version = jdbc.queryForObject("SELECT version FROM user_stories WHERE story_key = ? AND workspace_id = ?", Long.class, key, workspaceId);
            String currentTitle = currentTitle(workspaceId, key);
            String currentText = currentDescription(workspaceId, key);
            String base = baseJson(currentTitle, currentText);
            String ana1 = "{\"title\":\"" + title + "\",\"description\":" + quoted(currentText) + ",\"priority\":\"MEDIUM\",\"labels\":[\"api\"],\"version\":" + version + ",\"base\":" + base + "}";
            String bia1 = "{\"title\":\"" + currentTitle + "\",\"description\":\"" + text + "\",\"priority\":\"MEDIUM\",\"labels\":[\"api\"],\"version\":" + version + ",\"base\":" + base + "}";

            MvcResult[] results = concurrently(ana, ana1, bia, bia1, workspaceId, key);

            assertThat(results[0].getResponse().getStatus()).as("round %s ana", round).isEqualTo(200);
            assertThat(results[1].getResponse().getStatus()).as("round %s bia", round).isEqualTo(200);
            assertThat(currentTitle(workspaceId, key)).isEqualTo(title);
            assertThat(currentDescription(workspaceId, key)).isEqualTo(text);
            assertThat(jdbc.queryForObject("SELECT version FROM user_stories WHERE story_key = ? AND workspace_id = ?", Long.class, key, workspaceId))
                    .isEqualTo(version + 2);
        }
    }

    @Test
    void twoEditsOfTheSameFieldAtTheSameInstantLeaveExactlyOneAndRefuseTheOther() throws Exception {
        Account ana = account();
        Account bia = account();
        UUID workspaceId = workspaceOf(ana);
        join(workspaceId, bia, "MEMBER");
        String key = createStory(ana, workspaceId, "Original").get("key").asString();
        String mine = "{\"title\":\"%s\",\"priority\":\"MEDIUM\",\"labels\":[\"api\"],\"version\":0,\"base\":" + BASE + "}";

        MvcResult[] results = concurrently(ana, mine.formatted("By Ana"), bia, mine.formatted("By Bia"), workspaceId, key);

        int ok = 0;
        int refused = 0;
        for (MvcResult result : results) {
            if (result.getResponse().getStatus() == 200) ok++;
            if (result.getResponse().getStatus() == 409) {
                refused++;
                assertThat(body(result).get("code").asString()).isEqualTo("STORY_VERSION_CONFLICT");
                assertThat(body(result).get("conflicts").get(0).get("field").asString()).isEqualTo("title");
            }
        }
        assertThat(ok).isEqualTo(1);
        assertThat(refused).isEqualTo(1);
        assertThat(currentTitle(workspaceId, key)).isIn("By Ana", "By Bia");
        assertThat(jdbc.queryForObject("SELECT version FROM user_stories WHERE story_key = ? AND workspace_id = ?", Long.class, key, workspaceId)).isEqualTo(1L);
    }

    private String currentTitle(UUID workspaceId, String key) {
        return jdbc.queryForObject("SELECT title FROM user_stories WHERE story_key = ? AND workspace_id = ?", String.class, key, workspaceId);
    }

    private String currentDescription(UUID workspaceId, String key) {
        return jdbc.queryForObject("SELECT description FROM user_stories WHERE story_key = ? AND workspace_id = ?", String.class, key, workspaceId);
    }

    private String quoted(String text) {
        return text == null ? "null" : json.writeValueAsString(text);
    }

    private String baseJson(String title, String description) {
        return "{\"title\":" + quoted(title) + ",\"description\":" + quoted(description) + ",\"priority\":\"MEDIUM\",\"storyPoints\":null,"
                + "\"labels\":[\"api\"],\"acceptanceCriteria\":[]}";
    }

    @Test
    void thePresenceHeartbeatAcceptsTheFieldBeingTypedAndIgnoresItForAViewer() throws Exception {
        Account ana = account();
        Account viewer = account();
        UUID workspaceId = workspaceOf(ana);
        join(workspaceId, viewer, "VIEWER");
        String key = createStory(ana, workspaceId, "Original").get("key").asString();
        String tab = UUID.randomUUID().toString();

        for (Account who : new Account[] {ana, viewer}) {
            mockMvc.perform(as(who, post(base(workspaceId) + "/presence/heartbeat")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sessionId\":\"" + tab + "\",\"storyKey\":\"" + key + "\",\"editing\":\"description\"}"))
                    .andExpect(status().isNoContent());
        }
        mockMvc.perform(as(ana, post(base(workspaceId) + "/presence/heartbeat")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionId\":\"" + tab + "\",\"storyKey\":\"" + key + "\",\"editing\":\"labels\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anEditWithoutAVersionIsABadRequestAndAViewerIsStillForbidden() throws Exception {
        Account ana = account();
        Account viewer = account();
        UUID workspaceId = workspaceOf(ana);
        join(workspaceId, viewer, "VIEWER");
        String key = createStory(ana, workspaceId, "First").get("key").asString();

        assertThat(edit(ana, workspaceId, key, "{\"title\":\"No version\"}").getResponse().getStatus()).isEqualTo(400);
        assertThat(edit(ana, workspaceId, key, "{\"title\":\"Negative\",\"version\":-3}").getResponse().getStatus()).isEqualTo(400);
        assertThat(edit(viewer, workspaceId, key, "{\"title\":\"Viewer\",\"version\":0}").getResponse().getStatus()).isEqualTo(403);
        assertThat(edit(account(), workspaceId, key, "{\"title\":\"Stranger\",\"version\":0}").getResponse().getStatus()).isEqualTo(404);
    }
}
