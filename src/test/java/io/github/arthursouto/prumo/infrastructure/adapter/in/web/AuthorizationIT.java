package io.github.arthursouto.prumo.infrastructure.adapter.in.web;

import io.github.arthursouto.prumo.domain.model.workspace.Permission;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.WorkspaceRoutes.Route;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Authorization from the HTTP request down to PostgreSQL, through the real security chain: every route in
 * {@link WorkspaceRoutes} that needs more than VIEW is called as a viewer and as a member, with a body that passes
 * validation, so what answers is the use case's permission check; then the role change and its history end to end.
 */
@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class AuthorizationIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static final String PASSWORD = "s3cret-pass";

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        Path keys = writeKeyPair();
        registry.add("app.security.jwt.private-key", () -> "file:" + keys.resolve("private.pem"));
        registry.add("app.security.jwt.public-key", () -> "file:" + keys.resolve("public.pem"));
        registry.add("spring.security.oauth2.client.registration.github.client-id", () -> "test-client");
        registry.add("spring.security.oauth2.client.registration.github.client-secret", () -> "test-secret");
        registry.add("app.github.polling.enabled", () -> "false");
        registry.add("app.sprints.snapshots.enabled", () -> "false");
        registry.add("app.storage.cleanup.enabled", () -> "false");
        registry.add("app.storage.webp.convert-stored", () -> "false");
        registry.add("app.storage.root", () -> temporaryFolder("prumo-authorization").toString());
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

    /** A request that passes bean validation, so the answer comes from the use case and not from a 400. */
    private AbstractMockHttpServletRequestBuilder<?> call(Route route, UUID workspaceId) {
        String uri = route.path()
                .replace("{workspaceId}", workspaceId.toString())
                .replace("{id}", workspaceId.toString())
                .replace("{key}", "ZZZ-999")
                .replace("{storyKey}", "ZZZ-999")
                .replaceAll("\\{[A-Za-z]+Id}", UUID.randomUUID().toString());

        if (route.method().equals("POST") && (route.path().endsWith("/avatar") || route.path().endsWith("/evidences"))) {
            return multipart(uri).file(new MockMultipartFile("file", "a.png", "image/png", PNG));
        }

        AbstractMockHttpServletRequestBuilder<?> request = request(HttpMethod.valueOf(route.method()), uri);
        if (route.method().equals("GET") || route.method().equals("DELETE")) {
            return request;
        }

        return request.contentType(MediaType.APPLICATION_JSON).content(BODIES.getOrDefault(route.key(), "{}"));
    }

    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==");

    private static final String W = "/api/v1/workspaces/{workspaceId}";
    private static final String SPRINT = "{\"name\":\"S\",\"startDate\":\"2026-12-01\",\"endDate\":\"2026-12-14\"}";
    private static final Map<String, String> BODIES = Map.ofEntries(
            Map.entry("PUT /api/v1/workspaces/{id}", "{\"name\":\"Renamed\"}"),
            Map.entry("POST " + W + "/board/columns", "{\"name\":\"C\"}"),
            Map.entry("PUT " + W + "/board/columns/{columnId}", "{\"name\":\"C\"}"),
            Map.entry("PUT " + W + "/board/columns/order", "{\"columnIds\":[\"" + UUID.randomUUID() + "\"]}"),
            Map.entry("POST " + W + "/stories", "{\"title\":\"T\"}"),
            Map.entry("PUT " + W + "/stories/{key}", "{\"title\":\"T\",\"version\":0}"),
            Map.entry("PATCH " + W + "/stories/{key}/checklist/{itemId}", "{\"done\":true}"),
            Map.entry("PUT " + W + "/stories/{key}/move", "{\"columnId\":\"" + UUID.randomUUID() + "\"}"),
            Map.entry("POST " + W + "/stories/{key}/new-repository", "{\"name\":\"repo\"}"),
            Map.entry("POST " + W + "/stories/{storyKey}/subtasks", "{\"title\":\"T\"}"),
            Map.entry("PUT " + W + "/subtasks/{key}", "{\"title\":\"T\"}"),
            Map.entry("PUT " + W + "/subtasks/{key}/status", "{\"status\":\"IN_PROGRESS\"}"),
            Map.entry("POST " + W + "/subtasks/{key}/branch", "{\"name\":\"feature/x\"}"),
            Map.entry("POST " + W + "/stories/{key}/comments", "{\"body\":\"b\"}"),
            Map.entry("POST " + W + "/subtasks/{key}/comments", "{\"body\":\"b\"}"),
            Map.entry("PUT " + W + "/comments/{commentId}", "{\"body\":\"b\"}"),
            Map.entry("PUT " + W + "/evidences/{evidenceId}/criterion", "{\"criterionId\":\"" + UUID.randomUUID() + "\"}"),
            Map.entry("POST " + W + "/sprints", SPRINT),
            Map.entry("PUT " + W + "/sprints/{sprintId}", SPRINT),
            Map.entry("POST " + W + "/repositories", "{\"owner\":\"o\",\"name\":\"n\"}"),
            Map.entry("PUT " + W + "/members/{userId}/role", "{\"role\":\"ADMIN\"}"),
            Map.entry("POST " + W + "/members/invites", "{\"role\":\"MEMBER\"}")
    );

    /** Every route that needs more than VIEW; leaving (DELETE /members/me) is VIEW and is tested on its own. */
    private static List<Route> guarded() {
        return WorkspaceRoutes.ALL.stream().filter(route -> route.permission() != Permission.VIEW).toList();
    }

    @Test
    void aViewerIsRefusedOnEveryRouteThatChangesSomethingWithTheStandard403() throws Exception {
        Account owner = account();
        Account viewer = account();
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, viewer, "VIEWER");

        for (Route route : guarded()) {
            mockMvc.perform(as(viewer, call(route, workspaceId)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"))
                    .andExpect(jsonPath("$.permission").value(route.permission().name()));
        }

        // The only writes a viewer may do: leaving, and saying they are online (presence changes no workspace data)
        assertThat(WorkspaceRoutes.ALL.stream().filter(route -> !route.method().equals("GET") && route.permission() == Permission.VIEW))
                .extracting(Route::key)
                .containsExactly("DELETE /api/v1/workspaces/{workspaceId}/members/me",
                        "POST /api/v1/workspaces/{workspaceId}/presence/heartbeat");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM workspaces WHERE id = ?", Integer.class, workspaceId)).isEqualTo(1);
    }

    @Test
    void aMemberIsRefusedExactlyWhereTheirRoleFallsShort() throws Exception {
        Account owner = account();
        Account member = account();
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, member, "MEMBER");

        for (Route route : guarded()) {
            MvcResult result = mockMvc.perform(as(member, call(route, workspaceId))).andReturn();

            if (WorkspaceRole.MEMBER.grants(route.permission())) {
                assertThat(result.getResponse().getStatus()).as(route.key()).isNotEqualTo(403);
            } else {
                assertThat(result.getResponse().getStatus()).as(route.key()).isEqualTo(403);
                assertThat(body(result).get("permission").asString()).as(route.key()).isEqualTo(route.permission().name());
            }
        }
    }

    @Test
    void aMemberEditsAStoryButOnlyAnAdminDeletesIt() throws Exception {
        Account owner = account();
        Account admin = account();
        Account member = account();
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, admin, "ADMIN");
        join(workspaceId, member, "MEMBER");
        String key = body(mockMvc.perform(as(member, post(base(workspaceId) + "/stories")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Login\"}"))
                .andExpect(status().isCreated())
                .andReturn()).get("key").asString();

        mockMvc.perform(as(member, put(base(workspaceId) + "/stories/" + key)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Login page\",\"version\":0}"))
                .andExpect(status().isOk());
        mockMvc.perform(as(member, delete(base(workspaceId) + "/stories/" + key)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.permission").value("DELETE_STORIES"));
        mockMvc.perform(as(admin, delete(base(workspaceId) + "/stories/" + key)))
                .andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_stories WHERE workspace_id = ?", Integer.class, workspaceId)).isZero();
    }

    @Test
    void aRoleChangeHoldsOnTheNextRequestAndOnlyRealChangesAreRecorded() throws Exception {
        Account owner = account();
        Account person = account();
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, person, "MEMBER");
        String role = base(workspaceId) + "/members/" + person.id() + "/role";

        mockMvc.perform(as(owner, put(role)).contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"VIEWER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("VIEWER"));
        // the same token as before the change: the role is read from the database on every request
        mockMvc.perform(as(person, post(base(workspaceId) + "/stories")).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"T\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(person, get(base(workspaceId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("VIEWER"))
                .andExpect(jsonPath("$.permissions.length()").value(1));
        mockMvc.perform(as(owner, get(base(workspaceId) + "/members")))
                .andExpect(jsonPath("$[?(@.id == '" + person.id() + "')].role").value("VIEWER"))
                .andExpect(jsonPath("$[?(@.id == '" + owner.id() + "')].role").value("OWNER"));
        assertThat(history(workspaceId)).isEqualTo(1);

        mockMvc.perform(as(owner, put(role)).contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"VIEWER\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(as(owner, put(base(workspaceId) + "/members/" + owner.id() + "/role")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OWNER_PROTECTED"));
        mockMvc.perform(as(owner, put(role)).contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"OWNER\"}"))
                .andExpect(status().isUnprocessableContent());
        mockMvc.perform(as(person, put(role)).contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));
        assertThat(history(workspaceId)).isEqualTo(1);

        mockMvc.perform(as(owner, put(role)).contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MEMBER\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(as(person, post(base(workspaceId) + "/stories")).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"T\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(as(owner, get(base(workspaceId) + "/activity")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].from").value("VIEWER"))
                .andExpect(jsonPath("$[0].to").value("MEMBER"))
                .andExpect(jsonPath("$[0].actorId").value(owner.id().toString()))
                .andExpect(jsonPath("$[0].targetUserId").value(person.id().toString()));
    }

    @Test
    void onlyAdminsReadTheRoleHistoryAndNoOtherResponseCarriesIt() throws Exception {
        Account owner = account();
        Account admin = account();
        Account member = account();
        Account viewer = account();
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, admin, "ADMIN");
        join(workspaceId, member, "MEMBER");
        join(workspaceId, viewer, "VIEWER");
        mockMvc.perform(as(admin, put(base(workspaceId) + "/members/" + member.id() + "/role")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"VIEWER\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(as(admin, get(base(workspaceId) + "/activity"))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        for (Account reader : List.of(member, viewer)) {
            mockMvc.perform(as(reader, get(base(workspaceId) + "/activity")))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.permission").value("MANAGE_MEMBERS"));
            for (String path : List.of("/api/v1/workspaces", base(workspaceId), base(workspaceId) + "/members")) {
                mockMvc.perform(as(reader, get(path)))
                        .andExpect(status().isOk())
                        .andExpect(content().string(not(containsString("MEMBER_ROLE_CHANGED"))));
            }
        }
        mockMvc.perform(as(account(), get(base(workspaceId) + "/activity"))).andExpect(status().isNotFound());
    }

    @Test
    void aViewerCanStillLeave() throws Exception {
        Account owner = account();
        Account viewer = account();
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, viewer, "VIEWER");

        mockMvc.perform(as(viewer, delete(base(workspaceId) + "/members/me"))).andExpect(status().isNoContent());

        mockMvc.perform(as(viewer, get(base(workspaceId)))).andExpect(status().isNotFound());
    }
}
