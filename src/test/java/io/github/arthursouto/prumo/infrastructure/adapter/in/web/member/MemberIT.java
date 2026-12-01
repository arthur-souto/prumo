package io.github.arthursouto.prumo.infrastructure.adapter.in.web.member;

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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Listing, removing and leaving, from the HTTP request down to PostgreSQL, through the real security chain: the
 * membership row really goes away and the removed person loses access on their very next request.
 */
@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class MemberIT {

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
        registry.add("app.storage.root", () -> temporaryFolder("prumo-members").toString());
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

    private static MockHttpServletRequestBuilder as(Account account, MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + account.token());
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

    private String members(UUID workspaceId) {
        return "/api/v1/workspaces/" + workspaceId + "/members";
    }

    private boolean isMember(UUID workspaceId, Account account) {
        return jdbc.queryForObject("SELECT count(*) FROM workspace_members WHERE workspace_id = ? AND user_id = ?", Integer.class,
                workspaceId, account.id()) == 1;
    }

    private String roleOf(UUID workspaceId, Account account) {
        List<String> roles = jdbc.queryForList("SELECT role FROM workspace_members WHERE workspace_id = ? AND user_id = ?", String.class,
                workspaceId, account.id());
        return roles.isEmpty() ? null : roles.get(0);
    }

    @Test
    void theListShowsEachMembersEmailRoleAndJoinDateToTheMembersOnly() throws Exception {
        Account owner = account();
        Account member = account();
        Account stranger = account();
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, member, "MEMBER");

        mockMvc.perform(as(member, get(members(workspaceId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.id == '" + owner.id() + "')].email").value(owner.email()))
                .andExpect(jsonPath("$[?(@.id == '" + owner.id() + "')].role").value("OWNER"))
                .andExpect(jsonPath("$[?(@.id == '" + member.id() + "')].joinedAt").isNotEmpty());
        mockMvc.perform(as(stranger, get(members(workspaceId))))
                .andExpect(status().isNotFound())
                .andExpect(content().string(not(containsString(owner.email()))));
    }

    @Test
    void anAdminRemovesAMemberWhoLosesAccessOnTheNextRequest() throws Exception {
        Account owner = account();
        Account admin = account();
        Account member = account();
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, admin, "ADMIN");
        join(workspaceId, member, "MEMBER");
        mockMvc.perform(as(member, get("/api/v1/workspaces/" + workspaceId + "/board"))).andExpect(status().isOk());

        mockMvc.perform(as(member, delete(members(workspaceId) + "/" + admin.id()))).andExpect(status().isForbidden());
        mockMvc.perform(as(admin, delete(members(workspaceId) + "/" + member.id()))).andExpect(status().isNoContent());

        assertThat(isMember(workspaceId, member)).isFalse();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE id = ?", Integer.class, member.id())).isEqualTo(1);
        mockMvc.perform(as(member, get("/api/v1/workspaces/" + workspaceId + "/board"))).andExpect(status().isNotFound());
        mockMvc.perform(as(member, get(members(workspaceId)))).andExpect(status().isNotFound());
        mockMvc.perform(as(admin, delete(members(workspaceId) + "/" + member.id()))).andExpect(status().isNotFound());
    }

    @Test
    void theOwnerCanNeitherBeRemovedNorLeave() throws Exception {
        Account owner = account();
        Account admin = account();
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, admin, "ADMIN");

        mockMvc.perform(as(admin, delete(members(workspaceId) + "/" + owner.id())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OWNER_PROTECTED"));
        mockMvc.perform(as(owner, delete(members(workspaceId) + "/me")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OWNER_CANNOT_LEAVE"));
        mockMvc.perform(as(owner, delete(members(workspaceId) + "/" + owner.id())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OWNER_CANNOT_LEAVE"));

        assertThat(roleOf(workspaceId, owner)).isEqualTo("OWNER");
    }

    @Test
    void membersAndAdminsLeaveOnTheirOwn() throws Exception {
        Account owner = account();
        Account admin = account();
        Account member = account();
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, admin, "ADMIN");
        join(workspaceId, member, "MEMBER");

        mockMvc.perform(as(member, delete(members(workspaceId) + "/me"))).andExpect(status().isNoContent());
        mockMvc.perform(as(admin, delete(members(workspaceId) + "/" + admin.id()))).andExpect(status().isNoContent());

        assertThat(isMember(workspaceId, member)).isFalse();
        assertThat(isMember(workspaceId, admin)).isFalse();
        mockMvc.perform(as(member, get("/api/v1/workspaces"))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(as(member, delete(members(workspaceId) + "/me"))).andExpect(status().isNotFound());
    }
}
