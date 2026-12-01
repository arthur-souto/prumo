package io.github.arthursouto.prumo.infrastructure.adapter.in.web.invite;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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
 * Invites from the HTTP request down to PostgreSQL, through the real security chain: who manages them, the public
 * lookup, every way an acceptance can fail, and two people racing for the same link.
 */
@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class InviteIT {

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
        registry.add("app.storage.root", () -> temporaryFolder("prumo-invites").toString());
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

    private static String sha256(String value) throws NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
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

    private String invites(UUID workspaceId) {
        return "/api/v1/workspaces/" + workspaceId + "/members/invites";
    }

    private JsonNode invite(Account admin, UUID workspaceId, String body) throws Exception {
        return this.body(mockMvc.perform(as(admin, post(invites(workspaceId))).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn());
    }

    private static String tokenBody(String token) {
        return "{\"token\":\"" + token + "\"}";
    }

    private MvcResult accept(Account account, String token) throws Exception {
        return mockMvc.perform(as(account, post("/api/v1/invites/accept")).contentType(MediaType.APPLICATION_JSON).content(tokenBody(token)))
                .andReturn();
    }

    private String roleOf(UUID workspaceId, Account account) {
        List<String> roles = jdbc.queryForList("SELECT role FROM workspace_members WHERE workspace_id = ? AND user_id = ?", String.class,
                workspaceId, account.id());
        return roles.isEmpty() ? null : roles.get(0);
    }

    @Test
    void theWholeFlowFromCreatingTheLinkToJoiningTheBoard(CapturedOutput output) throws Exception {
        Account owner = account();
        Account ada = account();
        UUID workspaceId = workspaceOf(owner);

        JsonNode issued = invite(owner, workspaceId, "{\"email\":\"  " + ada.email().toUpperCase() + " \",\"role\":\"ADMIN\"}");
        String token = issued.get("token").asString();

        assertThat(token).matches("[A-Za-z0-9_-]{43}");
        assertThat(issued.get("invite").get("email").asString()).isEqualTo(ada.email());
        assertThat(jdbc.queryForObject("SELECT token_hash FROM workspace_invites WHERE id = ?", String.class,
                UUID.fromString(issued.get("invite").get("id").asString()))).isEqualTo(sha256(token));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM workspace_invites WHERE token_hash = ?", Integer.class, token)).isZero();

        mockMvc.perform(post("/api/v1/public/invites/lookup").contentType(MediaType.APPLICATION_JSON).content(tokenBody(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workspaceName").value("Team"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.invitedByName").value("U"))
                .andExpect(jsonPath("$.state").value("PENDING"))
                .andExpect(jsonPath("$.workspaceId").doesNotExist())
                .andExpect(jsonPath("$.email").doesNotExist());

        mockMvc.perform(post("/api/v1/invites/accept").contentType(MediaType.APPLICATION_JSON).content(tokenBody(token)))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(as(owner, post("/api/v1/invites/accept")).contentType(MediaType.APPLICATION_JSON).content(tokenBody(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("EMAIL_MISMATCH"));

        mockMvc.perform(as(ada, post("/api/v1/invites/accept")).contentType(MediaType.APPLICATION_JSON).content(tokenBody(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workspaceId").value(workspaceId.toString()))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.alreadyMember").value(false));

        assertThat(roleOf(workspaceId, ada)).isEqualTo("ADMIN");
        mockMvc.perform(as(ada, get("/api/v1/workspaces/" + workspaceId + "/board"))).andExpect(status().isOk());
        mockMvc.perform(as(ada, get(invites(workspaceId)))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(post("/api/v1/public/invites/lookup").contentType(MediaType.APPLICATION_JSON).content(tokenBody(token)))
                .andExpect(jsonPath("$.state").value("ACCEPTED"));

        Account late = account();
        mockMvc.perform(as(late, post("/api/v1/invites/accept")).contentType(MediaType.APPLICATION_JSON).content(tokenBody(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_USED"));

        assertThat(output.getAll()).doesNotContain(token);
    }

    @Test
    void onlyOwnersAndAdminsManageInvitesAndNobodyCanInviteAnOwner() throws Exception {
        Account owner = account();
        Account member = account();
        Account stranger = account();
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, member, "MEMBER");

        mockMvc.perform(as(member, post(invites(workspaceId))).contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MEMBER\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(member, get(invites(workspaceId)))).andExpect(status().isForbidden());
        mockMvc.perform(as(stranger, get(invites(workspaceId)))).andExpect(status().isNotFound());
        mockMvc.perform(get(invites(workspaceId))).andExpect(status().isUnauthorized());
        mockMvc.perform(as(owner, post(invites(workspaceId))).contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"OWNER\"}"))
                .andExpect(status().is(422));

        JsonNode issued = invite(owner, workspaceId, "{\"role\":\"MEMBER\"}");
        String id = issued.get("invite").get("id").asString();

        mockMvc.perform(as(member, post(invites(workspaceId) + "/" + id + "/reissue"))).andExpect(status().isForbidden());
        mockMvc.perform(as(member, delete(invites(workspaceId) + "/" + id))).andExpect(status().isForbidden());

        join(workspaceId, stranger, "ADMIN");
        mockMvc.perform(as(stranger, get(invites(workspaceId)))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].token").doesNotExist());
    }

    @Test
    void aMemberEmailOrASecondOpenInviteForTheSameEmailIsAConflict() throws Exception {
        Account owner = account();
        Account member = account();
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, member, "MEMBER");

        mockMvc.perform(as(owner, post(invites(workspaceId))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + member.email() + "\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isConflict());

        invite(owner, workspaceId, "{\"email\":\"new@test.dev\",\"role\":\"MEMBER\"}");
        mockMvc.perform(as(owner, post(invites(workspaceId))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"NEW@test.dev\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(as(owner, post(invites(workspaceId))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aNewLinkReplacesTheOldOneAndRevokingStopsIt() throws Exception {
        Account owner = account();
        Account ada = account();
        UUID workspaceId = workspaceOf(owner);
        JsonNode issued = invite(owner, workspaceId, "{\"role\":\"MEMBER\"}");
        String id = issued.get("invite").get("id").asString();
        String oldToken = issued.get("token").asString();

        String newToken = body(mockMvc.perform(as(owner, post(invites(workspaceId) + "/" + id + "/reissue")))
                .andExpect(status().isOk())
                .andReturn()).get("token").asString();

        assertThat(newToken).isNotEqualTo(oldToken);
        mockMvc.perform(post("/api/v1/public/invites/lookup").contentType(MediaType.APPLICATION_JSON).content(tokenBody(oldToken)))
                .andExpect(status().isNotFound());
        assertThat(accept(ada, oldToken).getResponse().getStatus()).isEqualTo(404);

        mockMvc.perform(as(owner, delete(invites(workspaceId) + "/" + id))).andExpect(status().isNoContent());
        mockMvc.perform(as(owner, delete(invites(workspaceId) + "/" + id))).andExpect(status().isConflict());
        mockMvc.perform(as(owner, post(invites(workspaceId) + "/" + id + "/reissue"))).andExpect(status().isConflict());

        MvcResult revoked = accept(ada, newToken);
        assertThat(revoked.getResponse().getStatus()).isEqualTo(409);
        assertThat(body(revoked).get("code").asString()).isEqualTo("REVOKED");
        assertThat(roleOf(workspaceId, ada)).isNull();
    }

    @Test
    void anExpiredInviteIsRefusedUntilANewLinkRenewsIt() throws Exception {
        Account owner = account();
        Account ada = account();
        UUID workspaceId = workspaceOf(owner);
        JsonNode issued = invite(owner, workspaceId, "{\"role\":\"MEMBER\"}");
        String id = issued.get("invite").get("id").asString();
        jdbc.update("UPDATE workspace_invites SET expires_at = now() - interval '1 minute' WHERE id = ?", UUID.fromString(id));

        mockMvc.perform(post("/api/v1/public/invites/lookup").contentType(MediaType.APPLICATION_JSON).content(tokenBody(issued.get("token").asString())))
                .andExpect(jsonPath("$.state").value("EXPIRED"));
        MvcResult expired = accept(ada, issued.get("token").asString());
        assertThat(expired.getResponse().getStatus()).isEqualTo(409);
        assertThat(body(expired).get("code").asString()).isEqualTo("EXPIRED");
        mockMvc.perform(as(owner, get(invites(workspaceId)))).andExpect(jsonPath("$[0].state").value("EXPIRED"));

        String renewed = body(mockMvc.perform(as(owner, post(invites(workspaceId) + "/" + id + "/reissue"))).andReturn()).get("token").asString();

        assertThat(accept(ada, renewed).getResponse().getStatus()).isEqualTo(200);
        assertThat(roleOf(workspaceId, ada)).isEqualTo("MEMBER");
    }

    @Test
    void anInviteForAnotherEmailIsRefusedAndStaysUsable() throws Exception {
        Account owner = account();
        Account ada = account();
        Account eve = account();
        UUID workspaceId = workspaceOf(owner);
        String token = invite(owner, workspaceId, "{\"email\":\"" + ada.email() + "\",\"role\":\"MEMBER\"}").get("token").asString();

        MvcResult refused = accept(eve, token);

        assertThat(refused.getResponse().getStatus()).isEqualTo(403);
        assertThat(body(refused).get("code").asString()).isEqualTo("EMAIL_MISMATCH");
        assertThat(roleOf(workspaceId, eve)).isNull();
        assertThat(accept(ada, token).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void aMemberOpeningAnInviteKeepsTheirRoleAndLeavesItForSomeoneElse() throws Exception {
        Account owner = account();
        Account ada = account();
        UUID workspaceId = workspaceOf(owner);
        String token = invite(owner, workspaceId, "{\"role\":\"ADMIN\"}").get("token").asString();

        mockMvc.perform(as(owner, post("/api/v1/invites/accept")).contentType(MediaType.APPLICATION_JSON).content(tokenBody(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyMember").value(true))
                .andExpect(jsonPath("$.role").value("OWNER"));

        assertThat(roleOf(workspaceId, owner)).isEqualTo("OWNER");
        assertThat(accept(ada, token).getResponse().getStatus()).isEqualTo(200);
        assertThat(roleOf(workspaceId, ada)).isEqualTo("ADMIN");
    }

    @Test
    void anUnknownTokenIsTheSame404AndIsNeverEchoed() throws Exception {
        Account someone = account();

        for (String token : new String[]{"guessed-token-123", UUID.randomUUID().toString()}) {
            mockMvc.perform(post("/api/v1/public/invites/lookup").contentType(MediaType.APPLICATION_JSON).content(tokenBody(token)))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("Invite not found"))
                    .andExpect(content().string(not(containsString(token))));
            mockMvc.perform(as(someone, post("/api/v1/invites/accept")).contentType(MediaType.APPLICATION_JSON).content(tokenBody(token)))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("Invite not found"));
        }
    }

    @Test
    void deletingTheWorkspaceTakesItsInvitesAlong() throws Exception {
        Account owner = account();
        UUID workspaceId = workspaceOf(owner);
        String token = invite(owner, workspaceId, "{\"role\":\"MEMBER\"}").get("token").asString();

        mockMvc.perform(as(owner, delete("/api/v1/workspaces/" + workspaceId))).andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM workspace_invites WHERE workspace_id = ?", Integer.class, workspaceId)).isZero();
        mockMvc.perform(post("/api/v1/public/invites/lookup").contentType(MediaType.APPLICATION_JSON).content(tokenBody(token)))
                .andExpect(status().isNotFound());
    }

    @Test
    void whenManyPeopleAcceptTheSameLinkAtOnceOnlyOneJoins() throws Exception {
        Account owner = account();
        UUID workspaceId = workspaceOf(owner);
        String token = invite(owner, workspaceId, "{\"role\":\"MEMBER\"}").get("token").asString();
        List<Account> people = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            people.add(account());
        }

        CountDownLatch start = new CountDownLatch(1);
        List<Integer> statuses = new ArrayList<>();
        List<String> codes = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(people.size())) {
            List<Future<MvcResult>> results = new ArrayList<>();
            for (Account person : people) {
                Callable<MvcResult> call = () -> {
                    start.await();
                    return accept(person, token);
                };
                results.add(pool.submit(call));
            }
            start.countDown();
            for (Future<MvcResult> result : results) {
                MvcResult done = result.get();
                statuses.add(done.getResponse().getStatus());
                if (done.getResponse().getStatus() != 200) {
                    codes.add(body(done).get("code").asString());
                }
            }
        }

        assertThat(statuses).containsOnly(200, 409).filteredOn(status -> status == 200).hasSize(1);
        assertThat(codes).hasSize(people.size() - 1).containsOnly("ALREADY_USED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM workspace_members WHERE workspace_id = ?", Integer.class, workspaceId))
                .isEqualTo(2);
        UUID winner = jdbc.queryForObject("SELECT accepted_by FROM workspace_invites WHERE workspace_id = ?", UUID.class, workspaceId);
        assertThat(people).extracting(Account::id).contains(winner);
        assertThat(jdbc.queryForObject("SELECT role FROM workspace_members WHERE workspace_id = ? AND user_id = ?", String.class, workspaceId, winner))
                .isEqualTo("MEMBER");
    }
}
