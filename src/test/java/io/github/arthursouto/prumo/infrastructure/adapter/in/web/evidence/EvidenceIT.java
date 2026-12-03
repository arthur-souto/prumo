package io.github.arthursouto.prumo.infrastructure.adapter.in.web.evidence;

import io.github.arthursouto.prumo.application.port.in.CleanOrphanEvidenceFilesUseCase;
import io.github.arthursouto.prumo.application.port.in.OptimizeStoredEvidencesUseCase;
import io.github.arthursouto.prumo.application.port.in.result.OrphanCleanup;
import io.github.arthursouto.prumo.application.port.in.result.StoredOptimization;
import io.github.arthursouto.prumo.infrastructure.adapter.out.image.Images;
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
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Evidences from the HTTP request down to PostgreSQL and the local disk driver, through the real security chain:
 * upload, type and size checks, who can reach what, the download headers and the criterion rules.
 */
@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class EvidenceIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static final String PASSWORD = "s3cret-pass";
    private static final Path STORAGE = temporaryFolder("prumo-evidencias");
    private static final byte[] PNG = png();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        Path keys = writeKeyPair();
        registry.add("app.security.jwt.private-key", () -> "file:" + keys.resolve("private.pem"));
        registry.add("app.security.jwt.public-key", () -> "file:" + keys.resolve("public.pem"));
        registry.add("spring.security.oauth2.client.registration.github.client-id", () -> "test-client");
        registry.add("spring.security.oauth2.client.registration.github.client-secret", () -> "test-secret");
        registry.add("app.github.polling.enabled", () -> "false");
        registry.add("app.sprints.snapshots.enabled", () -> "false");
        registry.add("app.storage.driver", () -> "local");
        registry.add("app.storage.root", STORAGE::toString);
        registry.add("app.storage.max-file-size", () -> "1KB");
        registry.add("app.storage.cleanup.enabled", () -> "false");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private CleanOrphanEvidenceFilesUseCase cleanOrphans;

    @Autowired
    private OptimizeStoredEvidencesUseCase optimizeStored;

    private final JsonMapper json = JsonMapper.builder().build();

    private record Account(UUID id, String token) {
    }

    private record Story(UUID workspaceId, String key, List<UUID> criteria) {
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

        return new Account(UUID.fromString(user.get("id").asString()), tokens.get("access_token").asString());
    }

    private static <T extends AbstractMockHttpServletRequestBuilder<?>> T as(Account account, T request) {
        request.header(HttpHeaders.AUTHORIZATION, "Bearer " + account.token());
        return request;
    }

    private Story storyOf(Account owner, String... criteria) throws Exception {
        JsonNode workspace = body(mockMvc.perform(as(owner, post("/api/v1/workspaces")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Team\"}"))
                .andExpect(status().isCreated())
                .andReturn());
        UUID workspaceId = UUID.fromString(workspace.get("id").asString());
        StringBuilder items = new StringBuilder();
        for (String text : criteria) {
            items.append(items.isEmpty() ? "" : ",").append("{\"text\":\"").append(text).append("\",\"done\":false}");
        }
        JsonNode story = body(mockMvc.perform(as(owner, post("/api/v1/workspaces/" + workspaceId + "/stories")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Login\",\"acceptanceCriteria\":[" + items + "]}"))
                .andExpect(status().isCreated())
                .andReturn());

        List<UUID> ids = story.get("acceptanceCriteria").valueStream().map(item -> UUID.fromString(item.get("id").asString())).toList();
        return new Story(workspaceId, story.get("key").asString(), ids);
    }

    private void join(UUID workspaceId, Account account) {
        join(workspaceId, account, "MEMBER");
    }

    private void join(UUID workspaceId, Account account, String role) {
        jdbc.update("INSERT INTO workspace_members (id, workspace_id, user_id, role, created_at) VALUES (?, ?, ?, ?, now())",
                UUID.randomUUID(), workspaceId, account.id(), role);
    }

    private MockMultipartHttpServletRequestBuilder upload(Story story, String declaredType, byte[] bytes) {
        MockMultipartHttpServletRequestBuilder request = multipart("/api/v1/workspaces/" + story.workspaceId() + "/stories/" + story.key() + "/evidences");
        request.file(new MockMultipartFile("file", "print.png", declaredType, bytes));
        return request;
    }

    private JsonNode uploaded(Account account, Story story) throws Exception {
        return body(mockMvc.perform(as(account, upload(story, "image/png", PNG))).andExpect(status().isCreated()).andReturn());
    }

    private String evidenceUrl(Story story, JsonNode evidence) {
        return "/api/v1/workspaces/" + story.workspaceId() + "/evidences/" + evidence.get("id").asString();
    }

    private String storageKeyOf(JsonNode evidence) {
        return jdbc.queryForObject("SELECT storage_key FROM story_evidences WHERE id = ?", String.class, UUID.fromString(evidence.get("id").asString()));
    }

    @Test
    void aValidImageIsStoredOnDiskUnderAServerKeyAndDownloadedWithSafeHeaders() throws Exception {
        Account owner = account();
        Story story = storyOf(owner);

        JsonNode evidence = uploaded(owner, story);

        String key = storageKeyOf(evidence);
        assertThat(key).matches("\\d{4}/\\d{2}/[0-9a-f-]{36}\\.png").doesNotContain("print");
        assertThat(STORAGE.resolve(key)).hasBinaryContent(PNG);
        assertThat(evidence.get("sha256").asString()).isEqualTo(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(PNG)));
        assertThat(evidence.get("size").asLong()).isEqualTo(PNG.length);

        mockMvc.perform(as(owner, get(evidenceUrl(story, evidence) + "/content")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().longValue("Content-Length", PNG.length))
                .andExpect(header().string("Cache-Control", containsString("private")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(PNG));
    }

    @Test
    void aRealPngIsStoredAsALosslessWebpThatIsServedAsSuch() throws Exception {
        Account owner = account();
        Story story = storyOf(owner);
        BufferedImage screenshot = new BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = screenshot.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, 64, 48);
        graphics.setColor(Color.RED);
        graphics.fillRect(8, 8, 20, 10);
        graphics.dispose();
        byte[] png = Images.encode(screenshot, "png");

        JsonNode evidence = body(mockMvc.perform(as(owner, upload(story, "image/png", png))).andExpect(status().isCreated()).andReturn());

        String key = storageKeyOf(evidence);
        byte[] stored = Files.readAllBytes(STORAGE.resolve(key));
        assertThat(key).endsWith(".webp");
        assertThat(evidence.get("contentType").asString()).isEqualTo("image/webp");
        assertThat(evidence.get("size").asLong()).isEqualTo(stored.length).isLessThan(png.length);
        assertThat(evidence.get("sha256").asString()).isEqualTo(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(stored)));
        assertThat(Images.isWebp(stored)).isTrue();
        assertThat(Images.decode(stored).getRGB(10, 10)).isEqualTo(Color.RED.getRGB());

        mockMvc.perform(as(owner, get(evidenceUrl(story, evidence) + "/content")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/webp"))
                .andExpect(content().bytes(stored));
    }

    @Test
    void contentThatIsNotAnAcceptedImageIsRefusedEvenWithAnImageContentType() throws Exception {
        Account owner = account();
        Story story = storyOf(owner);

        mockMvc.perform(as(owner, upload(story, "text/plain", "just text".getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_TYPE"));
        mockMvc.perform(as(owner, upload(story, "image/png", "<svg onload=alert(1)>".getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isUnsupportedMediaType());
        mockMvc.perform(as(owner, upload(story, "image/png", "GIF89a......".getBytes(StandardCharsets.US_ASCII))))
                .andExpect(status().isUnsupportedMediaType());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM story_evidences WHERE workspace_id = ?", Integer.class, story.workspaceId())).isZero();
    }

    @Test
    void aFileOverTheLimitIsRefusedAndNothingIsLeftOnDisk() throws Exception {
        Account owner = account();
        Story story = storyOf(owner);
        byte[] big = new byte[2048];
        System.arraycopy(PNG, 0, big, 0, 16);
        long filesBefore = filesOnDisk();

        mockMvc.perform(as(owner, upload(story, "image/png", big)))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.code").value("TOO_LARGE"));

        assertThat(filesOnDisk()).isEqualTo(filesBefore);
    }

    @Test
    void withoutATokenNothingIsReachable() throws Exception {
        Account owner = account();
        Story story = storyOf(owner);
        JsonNode evidence = uploaded(owner, story);

        mockMvc.perform(upload(story, "image/png", PNG)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(evidenceUrl(story, evidence) + "/content")).andExpect(status().isUnauthorized());
    }

    @Test
    void someoneOutsideTheWorkspaceGets404AndAMemberWhoDidNotUploadIt403OnRemoval() throws Exception {
        Account owner = account();
        Account stranger = account();
        Account member = account();
        Story story = storyOf(owner);
        join(story.workspaceId(), member);
        JsonNode evidence = uploaded(owner, story);
        String url = evidenceUrl(story, evidence);

        mockMvc.perform(as(stranger, get("/api/v1/workspaces/" + story.workspaceId() + "/stories/" + story.key() + "/evidences")))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(stranger, upload(story, "image/png", PNG))).andExpect(status().isNotFound());
        mockMvc.perform(as(stranger, get(url + "/content"))).andExpect(status().isNotFound());
        mockMvc.perform(as(stranger, delete(url))).andExpect(status().isNotFound());

        mockMvc.perform(as(member, get(url + "/content"))).andExpect(status().isOk());
        mockMvc.perform(as(member, get(url))).andExpect(jsonPath("$.removable").value(false));
        mockMvc.perform(as(member, delete(url))).andExpect(status().isForbidden());

        String key = storageKeyOf(evidence);
        mockMvc.perform(as(owner, delete(url))).andExpect(status().isNoContent());
        assertThat(STORAGE.resolve(key)).doesNotExist();
        mockMvc.perform(as(owner, get(url + "/content"))).andExpect(status().isNotFound());
    }

    @Test
    void aWorkspaceAdminRemovesAnEvidenceSomeoneElseUploaded() throws Exception {
        Account owner = account();
        Account member = account();
        Account admin = account();
        Story story = storyOf(owner);
        join(story.workspaceId(), member);
        join(story.workspaceId(), admin, "ADMIN");
        JsonNode evidence = uploaded(member, story);
        String url = evidenceUrl(story, evidence);
        String key = storageKeyOf(evidence);

        mockMvc.perform(as(admin, get(url)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mine").value(false))
                .andExpect(jsonPath("$.removable").value(true));

        mockMvc.perform(as(admin, delete(url))).andExpect(status().isNoContent());

        assertThat(STORAGE.resolve(key)).doesNotExist();
        JsonNode history = body(mockMvc.perform(as(owner, get("/api/v1/workspaces/" + story.workspaceId() + "/stories/" + story.key() + "/activity")))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(history.valueStream().filter(entry -> entry.get("type").asString().equals("EVIDENCE_REMOVED")).toList())
                .singleElement()
                .satisfies(entry -> assertThat(entry.toString()).contains(admin.id().toString()));
    }

    @Test
    void anEvidenceIsTiedOnlyToCriteriaOfItsStoryAndLosesTheTieWhenTheCriterionGoes() throws Exception {
        Account owner = account();
        Story story = storyOf(owner, "Shows an error", "Remembers the email");
        Story other = storyOf(owner, "Elsewhere");
        JsonNode evidence = uploaded(owner, story);
        String url = evidenceUrl(story, evidence);

        mockMvc.perform(as(owner, put(url + "/criterion")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"criterionId\":\"" + other.criteria().get(0) + "\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(owner, put(url + "/criterion")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"criterionId\":\"" + story.criteria().get(0) + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.criterionId").value(story.criteria().get(0).toString()));

        mockMvc.perform(as(owner, put("/api/v1/workspaces/" + story.workspaceId() + "/stories/" + story.key())).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Login\",\"acceptanceCriteria\":[{\"id\":\"" + story.criteria().get(1) + "\",\"text\":\"Remembers the email\",\"done\":true}],\"version\":0}"))
                .andExpect(status().isOk());

        mockMvc.perform(as(owner, get(url)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.criterionId").doesNotExist());

        JsonNode history = body(mockMvc.perform(as(owner, get("/api/v1/workspaces/" + story.workspaceId() + "/stories/" + story.key() + "/activity")))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(history.valueStream().map(entry -> entry.get("type").asString()).toList())
                .contains("EVIDENCE_ADDED", "EVIDENCE_LINKED");
    }

    @Test
    void anEvidenceOfASubtaskShowsOnItsStoryAndStaysThereWhenTheSubtaskIsRemoved() throws Exception {
        Account owner = account();
        Story story = storyOf(owner);
        String workspace = "/api/v1/workspaces/" + story.workspaceId();
        JsonNode subtask = body(mockMvc.perform(as(owner, post(workspace + "/stories/" + story.key() + "/subtasks")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Wire the form\"}"))
                .andExpect(status().isCreated())
                .andReturn());
        String key = subtask.get("key").asString();
        MockMultipartHttpServletRequestBuilder request = multipart(workspace + "/subtasks/" + key + "/evidences");
        request.file(new MockMultipartFile("file", "print.png", "image/png", PNG));
        JsonNode evidence = body(mockMvc.perform(as(owner, request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subtaskKey").value(key))
                .andReturn());
        uploaded(owner, story);

        mockMvc.perform(as(owner, get(workspace + "/subtasks/" + key + "/evidences")))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(evidence.get("id").asString()));
        mockMvc.perform(as(owner, get(workspace + "/stories/" + story.key() + "/evidences")))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].subtaskKey").value(key))
                .andExpect(jsonPath("$[1].subtaskKey").doesNotExist());

        mockMvc.perform(as(owner, delete(workspace + "/subtasks/" + key))).andExpect(status().isNoContent());

        mockMvc.perform(as(owner, get(workspace + "/stories/" + story.key() + "/evidences")))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].subtaskKey").doesNotExist());
        assertThat(STORAGE.resolve(storageKeyOf(evidence))).exists();
    }

    @Test
    void deletingTheStoryRemovesItsFilesFromDisk() throws Exception {
        Account owner = account();
        Story story = storyOf(owner);
        String first = storageKeyOf(uploaded(owner, story));
        String second = storageKeyOf(uploaded(owner, story));

        mockMvc.perform(as(owner, delete("/api/v1/workspaces/" + story.workspaceId() + "/stories/" + story.key())))
                .andExpect(status().isNoContent());

        assertThat(STORAGE.resolve(first)).doesNotExist();
        assertThat(STORAGE.resolve(second)).doesNotExist();
    }

    @Test
    void deletingTheWorkspaceRemovesTheFilesOfAllItsStories() throws Exception {
        Account owner = account();
        Story story = storyOf(owner);
        String first = storageKeyOf(uploaded(owner, story));
        String second = storageKeyOf(uploaded(owner, story));

        mockMvc.perform(as(owner, delete("/api/v1/workspaces/" + story.workspaceId()))).andExpect(status().isNoContent());

        assertThat(STORAGE.resolve(first)).doesNotExist();
        assertThat(STORAGE.resolve(second)).doesNotExist();
    }

    @Test
    void theCleanupRemovesOldFilesWithoutAnEvidenceAndKeepsTheRest() throws Exception {
        Account owner = account();
        Story story = storyOf(owner);
        JsonNode evidence = uploaded(owner, story);
        String referenced = storageKeyOf(evidence);
        Path folder = Files.createDirectories(STORAGE.resolve("2020/01"));
        Path orphan = Files.write(folder.resolve(UUID.randomUUID() + ".png"), PNG);
        Path youngOrphan = Files.write(folder.resolve(UUID.randomUUID() + ".png"), PNG);
        FileTime old = FileTime.from(Instant.now().minus(Duration.ofDays(3)));
        Files.setLastModifiedTime(orphan, old);
        Files.setLastModifiedTime(STORAGE.resolve(referenced), old);

        OrphanCleanup result = cleanOrphans.execute();

        assertThat(orphan).doesNotExist();
        assertThat(youngOrphan).exists();
        assertThat(STORAGE.resolve(referenced)).hasBinaryContent(PNG);
        assertThat(result.removed()).isPositive();
        mockMvc.perform(as(owner, get(evidenceUrl(story, evidence) + "/content"))).andExpect(status().isOk());
    }

    @Test
    void anEvidenceStoredBeforeTheConversionIsConvertedKeepingItsLinkAndHistory() throws Exception {
        Account owner = account();
        Story story = storyOf(owner, "Shows an error");
        BufferedImage screenshot = new BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = screenshot.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, 64, 48);
        graphics.setColor(Color.BLUE);
        graphics.fillRect(4, 4, 30, 12);
        graphics.dispose();
        byte[] png = Images.encode(screenshot, "png");
        String oldKey = "2025/06/" + UUID.randomUUID() + ".png";
        Files.createDirectories(STORAGE.resolve("2025/06"));
        Files.write(STORAGE.resolve(oldKey), png);
        UUID id = UUID.randomUUID();
        UUID storyId = jdbc.queryForObject("SELECT id FROM user_stories WHERE workspace_id = ? AND story_key = ?", UUID.class, story.workspaceId(), story.key());
        jdbc.update("""
                INSERT INTO story_evidences (id, workspace_id, story_id, criterion_id, storage_key, content_type, size_bytes, sha256, author_id, created_at, optimized)
                VALUES (?, ?, ?, ?, ?, 'image/png', ?, ?, ?, now(), FALSE)""",
                id, story.workspaceId(), storyId, story.criteria().get(0), oldKey, png.length,
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(png)), owner.id());

        StoredOptimization result = optimizeStored.execute();

        assertThat(result.converted()).isGreaterThanOrEqualTo(1);
        assertThat(STORAGE.resolve(oldKey)).doesNotExist();
        JsonNode evidence = body(mockMvc.perform(as(owner, get("/api/v1/workspaces/" + story.workspaceId() + "/evidences/" + id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contentType").value("image/webp"))
                .andExpect(jsonPath("$.criterionId").value(story.criteria().get(0).toString()))
                .andReturn());
        String newKey = storageKeyOf(evidence);
        byte[] stored = Files.readAllBytes(STORAGE.resolve(newKey));
        assertThat(newKey).endsWith(".webp");
        assertThat(evidence.get("size").asLong()).isEqualTo(stored.length).isLessThan(png.length);
        assertThat(Images.decode(stored).getRGB(10, 10)).isEqualTo(Color.BLUE.getRGB());
        assertThat(jdbc.queryForObject("SELECT optimized FROM story_evidences WHERE id = ?", Boolean.class, id)).isTrue();
        assertThat(optimizeStored.execute().checked()).isZero();
    }

    @Test
    void anUploadIsMarkedAsAlreadyThroughTheConversion() throws Exception {
        Account owner = account();
        Story story = storyOf(owner);

        JsonNode evidence = uploaded(owner, story);

        assertThat(jdbc.queryForObject("SELECT optimized FROM story_evidences WHERE id = ?", Boolean.class, UUID.fromString(evidence.get("id").asString()))).isTrue();
    }

    private long filesOnDisk() throws IOException {
        try (Stream<Path> walk = Files.walk(STORAGE)) {
            return walk.filter(Files::isRegularFile).count();
        }
    }
}
