package io.github.arthursouto.prumo.infrastructure.adapter.in.mcp;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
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
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The MCP server over a real socket and the real security chain, spoken to by the MCP Java SDK's own client: an agent
 * with a personal access token reads what it needs, sees only what the token's owner may see, and is refused without a
 * token or from a browser on another origin.
 */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class McpIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static final String PASSWORD = "s3cret-pass";
    private static final String TOOLS_LIST = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}";
    private static final List<String> READ_TOOLS = List.of(
            "list_workspaces", "get_board", "search_stories", "get_story", "suggest_branch");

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
        registry.add("app.storage.root", () -> temporaryFolder("prumo-mcp").toString());
    }

    @LocalServerPort
    private int port;

    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient http = HttpClient.newHttpClient();
    private final List<McpSyncClient> clients = new ArrayList<>();

    @AfterEach
    void closeClients() {
        clients.forEach(McpSyncClient::closeGracefully);
    }

    @Test
    void anAgentWithAPersonalAccessTokenReadsTheStoryItWillWorkOn() throws Exception {
        String session = session();
        String workspaceId = send("POST", "/api/v1/workspaces", session, "{\"name\":\"Team\"}").get("id").asString();
        String storyKey = send("POST", "/api/v1/workspaces/" + workspaceId + "/stories", session,
                "{\"title\":\"Login with GitHub\",\"priority\":\"HIGH\",\"storyPoints\":5,"
                        + "\"acceptanceCriteria\":[{\"text\":\"A GitHub button on the login page\",\"done\":false}]}")
                .get("key").asString();
        String subtaskKey = send("POST", "/api/v1/workspaces/" + workspaceId + "/stories/" + storyKey + "/subtasks",
                session, "{\"title\":\"Write the callback\"}").get("key").asString();

        McpSyncClient agent = client(personalToken(session));
        agent.initialize();

        assertThat(agent.listTools().tools()).extracting(Tool::name).containsExactlyInAnyOrder(
                "list_workspaces", "get_board", "search_stories", "get_story", "suggest_branch",
                "move_story", "set_criterion_done", "change_subtask_status", "create_subtask", "add_comment");
        assertThat(agent.listTools().tools()).filteredOn(tool -> READ_TOOLS.contains(tool.name()))
                .hasSize(5)
                .allSatisfy(tool -> assertThat(tool.annotations().readOnlyHint()).isTrue());
        assertThat(agent.listTools().tools()).filteredOn(tool -> !READ_TOOLS.contains(tool.name()))
                .hasSize(5)
                .allSatisfy(tool -> {
                    assertThat(tool.annotations().readOnlyHint()).isFalse();
                    assertThat(tool.annotations().destructiveHint()).isFalse();
                });

        assertThat(text(agent.callTool(new CallToolRequest("list_workspaces", Map.of())))).contains(workspaceId);

        CallToolResult story = agent.callTool(new CallToolRequest("get_story",
                Map.of("workspaceId", workspaceId, "key", storyKey.toLowerCase())));
        assertThat(story.isError()).isFalse();
        JsonNode body = json.readTree(text(story));
        assertThat(body.get("acceptanceCriteria").get(0).get("text").asString()).isEqualTo("A GitHub button on the login page");
        assertThat(body.get("subtasks").get(0).get("key").asString()).isEqualTo(subtaskKey);

        CallToolResult branch = agent.callTool(new CallToolRequest("suggest_branch",
                Map.of("workspaceId", workspaceId, "key", subtaskKey)));
        assertThat(text(branch)).isEqualTo("feature/" + subtaskKey + "-write-the-callback");
    }

    @Test
    void theToolsShowOnlyWhatTheTokensOwnerMaySee() throws Exception {
        String owner = session();
        String workspaceId = send("POST", "/api/v1/workspaces", owner, "{\"name\":\"Private\"}").get("id").asString();

        McpSyncClient stranger = client(personalToken(session()));
        stranger.initialize();

        assertThat(text(stranger.callTool(new CallToolRequest("list_workspaces", Map.of())))).isEqualTo("[]");

        CallToolResult board = stranger.callTool(new CallToolRequest("get_board", Map.of("workspaceId", workspaceId)));
        assertThat(board.isError()).isTrue();
        assertThat(text(board)).contains("Workspace not found");
    }

    @Test
    void theEndpointRefusesARequestWithoutAToken() throws Exception {
        assertThat(listTools(Map.of()).statusCode()).isEqualTo(401);
    }

    @Test
    void aBrowserFromAnotherOriginIsRefused() throws Exception {
        String token = personalToken(session());

        assertThat(listTools(Map.of("Authorization", "Bearer " + token, "Origin", "http://evil.example")).statusCode())
                .isEqualTo(403);
    }

    @Test
    void theSettingsScreenShowsTheToolsAndTheAgentsThatConnected() throws Exception {
        String session = session();
        String token = personalToken(session);

        McpSyncClient agent = client(token);
        agent.initialize();
        agent.listTools();
        agent.callTool(new CallToolRequest("list_workspaces", Map.of()));

        JsonNode overview = overview(session);
        assertThat(overview.get("tools")).hasSize(10);
        JsonNode board = tool(overview, "get_board");
        assertThat(board.get("readOnly").asBoolean()).isTrue();
        assertThat(board.get("parameters").get(0).get("name").asString()).isEqualTo("workspaceId");
        assertThat(tool(overview, "move_story").get("readOnly").asBoolean()).isFalse();
        assertThat(overview.get("connections")).hasSize(1);
        JsonNode connection = overview.get("connections").get(0);
        assertThat(connection.get("clientName").asString()).isNotBlank();
        assertThat(connection.get("tokenName").asString()).isEqualTo("agent");
        assertThat(connection.get("tokenActive").asBoolean()).isTrue();

        // connecting again with the same client moves the same line forward, and nobody else sees it
        client(token).initialize();
        assertThat(overview(session).get("connections")).hasSize(1);
        assertThat(overview(session()).get("connections")).isEmpty();

        // the overview belongs to the account: a personal access token cannot read it
        assertThat(get("/api/v1/users/me/mcp", token).statusCode()).isEqualTo(403);
    }

    private static JsonNode tool(JsonNode overview, String name) {
        for (JsonNode tool : overview.get("tools")) {
            if (name.equals(tool.get("name").asString())) {
                return tool;
            }
        }

        throw new AssertionError("The overview has no tool " + name);
    }

    private JsonNode overview(String session) throws Exception {
        HttpResponse<String> response = get("/api/v1/users/me/mcp", session);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return json.readTree(response.body());
    }

    private HttpResponse<String> get(String path, String bearer) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create(url(path))).header("Authorization", "Bearer " + bearer).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    /** A raw tools/list request, for what the SDK client does not let a test control. */
    private HttpResponse<String> listTools(Map<String, String> headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url("/mcp")))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(TOOLS_LIST));
        headers.forEach(request::header);

        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** The MCP Java SDK's own client, as an agent would connect. */
    private McpSyncClient client(String bearer) {
        McpSyncClient client = McpClient.sync(HttpClientStreamableHttpTransport.builder(url(""))
                        .endpoint("/mcp")
                        .requestBuilder(HttpRequest.newBuilder().header("Authorization", "Bearer " + bearer))
                        .build())
                .requestTimeout(Duration.ofSeconds(10))
                .build();
        clients.add(client);
        return client;
    }

    private static String text(CallToolResult result) {
        return ((TextContent) result.content().getFirst()).text();
    }

    /** A new account, signed in: the access token of a browser session. */
    private String session() throws Exception {
        String email = UUID.randomUUID() + "@test.dev";
        send("POST", "/api/v1/auth/register", null,
                "{\"name\":\"U\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}");

        return send("POST", "/api/v1/auth/login", null, "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}")
                .get("access_token").asString();
    }

    private String personalToken(String session) throws Exception {
        return send("POST", "/api/v1/users/me/tokens", session,
                "{\"name\":\"agent\",\"scope\":\"READ\",\"expiresInDays\":30}").get("token").asString();
    }

    private JsonNode send(String method, String path, String token, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url(path)))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(path + ": " + response.body()).isBetween(200, 299);
        return json.readTree(response.body());
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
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
