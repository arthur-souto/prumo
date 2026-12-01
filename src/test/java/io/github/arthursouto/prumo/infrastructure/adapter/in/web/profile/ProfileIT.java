package io.github.arthursouto.prumo.infrastructure.adapter.in.web.profile;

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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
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
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The profile and the pictures from the HTTP request down to PostgreSQL, through the real security chain. */
@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class ProfileIT {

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
        registry.add("app.storage.root", () -> temporaryFolder("prumo-profile").toString());
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final JsonMapper json = JsonMapper.builder().build();

    private record Account(UUID id, String email, String token, String refreshToken) {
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

        return new Account(UUID.fromString(user.get("id").asString()), email, tokens.get("access_token").asString(),
                tokens.get("refresh_token").asString());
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

    private static byte[] png() {
        BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.ORANGE);
        graphics.fillRect(0, 0, 64, 64);
        graphics.dispose();

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static MockMultipartHttpServletRequestBuilder upload(Account account, String path, byte[] content) {
        MockMultipartHttpServletRequestBuilder request = multipart(path).file(new MockMultipartFile("file", "picture.png", "image/png", content));
        request.header(HttpHeaders.AUTHORIZATION, "Bearer " + account.token());
        return request;
    }

    private int avatarCount() {
        return jdbc.queryForObject("SELECT count(*) FROM avatars", Integer.class);
    }

    @Test
    void aPersonChangesTheirNameAndPictureAndOthersSeeIt() throws Exception {
        Account ada = account();
        Account bob = account();
        int before = avatarCount();

        mockMvc.perform(as(ada, put("/api/v1/users/me")).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"  Ada Lovelace \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ada Lovelace"))
                .andExpect(jsonPath("$.email").value(ada.email()))
                .andExpect(jsonPath("$.hasPassword").value(true));

        String first = body(mockMvc.perform(upload(ada, "/api/v1/users/me/avatar", png()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").value(startsWith("/api/v1/avatars/")))
                .andReturn()).get("avatarUrl").asString();
        String second = body(mockMvc.perform(upload(ada, "/api/v1/users/me/avatar", png()))
                .andExpect(status().isOk())
                .andReturn()).get("avatarUrl").asString();

        assertThat(second).isNotEqualTo(first);
        assertThat(avatarCount()).isEqualTo(before + 1);

        MvcResult picture = mockMvc.perform(as(bob, get(second))).andExpect(status().isOk()).andReturn();
        assertThat(picture.getResponse().getContentType()).isIn("image/png", "image/webp");
        assertThat(picture.getResponse().getContentAsByteArray()).isNotEmpty();
        assertThat(picture.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("private").contains("immutable");
        mockMvc.perform(as(bob, get(first))).andExpect(status().isNotFound());
        mockMvc.perform(get(second)).andExpect(status().isUnauthorized());

        mockMvc.perform(as(ada, get("/api/v1/users/me"))).andExpect(jsonPath("$.avatarUrl").value(second));

        mockMvc.perform(as(ada, delete("/api/v1/users/me/avatar")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").isEmpty());
        mockMvc.perform(as(bob, get(second))).andExpect(status().isNotFound());
        assertThat(avatarCount()).isEqualTo(before);
    }

    @Test
    void anythingButAPngJpegOrWebpUpTo2MbIsRejected() throws Exception {
        Account ada = account();
        int before = avatarCount();

        mockMvc.perform(upload(ada, "/api/v1/users/me/avatar", "GIF89a not really".getBytes()))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_TYPE"));

        byte[] large = new byte[2 * 1024 * 1024 + 1];
        System.arraycopy(png(), 0, large, 0, 8);
        mockMvc.perform(upload(ada, "/api/v1/users/me/avatar", large))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.code").value("TOO_LARGE"));

        assertThat(avatarCount()).isEqualTo(before);
        mockMvc.perform(as(ada, get("/api/v1/users/me"))).andExpect(jsonPath("$.avatarUrl").isEmpty());
    }

    @Test
    void changingThePasswordEndsEverySessionAndOnlyTheNewOneWorks() throws Exception {
        Account ada = account();

        mockMvc.perform(as(ada, put("/api/v1/users/me/password")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"wrong-pass\",\"newPassword\":\"brand-new-pass\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("currentPassword"));

        mockMvc.perform(as(ada, put("/api/v1/users/me/password")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"brand-new-pass\"}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refresh_token\":\"" + ada.refreshToken() + "\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + ada.email() + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + ada.email() + "\",\"password\":\"brand-new-pass\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void ownersAndAdminsChangeTheWorkspacePictureAndMembersOnlySeeIt() throws Exception {
        Account owner = account();
        Account admin = account();
        Account member = account();
        Account outsider = account();
        UUID workspaceId = workspaceOf(owner);
        join(workspaceId, admin, "ADMIN");
        join(workspaceId, member, "MEMBER");
        String avatar = "/api/v1/workspaces/" + workspaceId + "/avatar";

        mockMvc.perform(upload(member, avatar, png())).andExpect(status().isForbidden());
        mockMvc.perform(as(member, delete(avatar))).andExpect(status().isForbidden());
        mockMvc.perform(upload(outsider, avatar, png())).andExpect(status().isNotFound());

        String url = body(mockMvc.perform(upload(admin, avatar, png()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andReturn()).get("avatarUrl").asString();

        mockMvc.perform(as(member, get("/api/v1/workspaces/" + workspaceId)))
                .andExpect(jsonPath("$.avatarUrl").value(url))
                .andExpect(jsonPath("$.role").value("MEMBER"));
        mockMvc.perform(as(member, get(url))).andExpect(status().isOk());

        mockMvc.perform(as(owner, delete("/api/v1/workspaces/" + workspaceId))).andExpect(status().isNoContent());
        mockMvc.perform(as(owner, get(url))).andExpect(status().isNotFound());
    }
}
