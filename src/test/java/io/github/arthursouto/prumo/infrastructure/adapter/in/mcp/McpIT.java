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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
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

    @Autowired
    private JdbcTemplate jdbc;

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
                "create_story", "rename_story", "move_story", "set_criterion_done", "change_subtask_status",
                "create_subtask", "add_comment");
        assertThat(agent.listTools().tools()).filteredOn(tool -> READ_TOOLS.contains(tool.name()))
                .hasSize(5)
                .allSatisfy(tool -> assertThat(tool.annotations().readOnlyHint()).isTrue());
        assertThat(agent.listTools().tools()).filteredOn(tool -> !READ_TOOLS.contains(tool.name()))
                .hasSize(7)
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
    void anAgentWithAWriteTokenWorksTheStoryAndLeavesItsMarkInTheHistory() throws Exception {
        Account owner = account();
        Work work = work(owner.session());
        McpSyncClient agent = client(personalToken(owner.session(), "WRITE"));
        agent.initialize();

        CallToolResult moved = agent.callTool(call("move_story", Map.of(
                "workspaceId", work.workspaceId(), "key", work.storyKey().toLowerCase(), "columnId", work.progressColumn())));
        CallToolResult ticked = agent.callTool(call("set_criterion_done", Map.of(
                "workspaceId", work.workspaceId(), "key", work.storyKey(), "criterionId", work.criterionId(), "done", true)));
        CallToolResult started = agent.callTool(call("change_subtask_status", Map.of(
                "workspaceId", work.workspaceId(), "key", work.subtaskKey(), "status", "IN_PROGRESS")));
        CallToolResult created = agent.callTool(call("create_subtask", Map.of(
                "workspaceId", work.workspaceId(), "storyKey", work.storyKey(), "title", "Cover it with tests")));
        CallToolResult onStory = agent.callTool(call("add_comment", Map.of(
                "workspaceId", work.workspaceId(), "storyKey", work.storyKey(), "body", "Started")));
        CallToolResult onSubtask = agent.callTool(call("add_comment", Map.of(
                "workspaceId", work.workspaceId(), "subtaskKey", work.subtaskKey(), "body", "Callback written")));

        assertThat(List.of(moved, ticked, started, created, onStory, onSubtask))
                .allSatisfy(result -> assertThat(result.isError()).as(text(result)).isFalse());
        assertThat(json.readTree(text(moved)).get("columnId").asString()).isEqualTo(work.progressColumn());
        assertThat(json.readTree(text(ticked)).get("acceptanceCriteria").get(0).get("done").asBoolean()).isTrue();
        assertThat(json.readTree(text(started)).get("status").asString()).isEqualTo("IN_PROGRESS");
        assertThat(json.readTree(text(created)).get("status").asString()).isEqualTo("TO_DO");
        assertThat(json.readTree(text(onSubtask)).get("subtaskKey").asString()).isEqualTo(work.subtaskKey());

        JsonNode story = story(owner.session(), work);
        assertThat(story.get("columnId").asString()).isEqualTo(work.progressColumn());
        assertThat(story.get("columnSource").asString()).isEqualTo("AGENT");
        assertThat(story.get("acceptanceCriteria").get(0).get("done").asBoolean()).isTrue();
        JsonNode subtask = send("GET", "/api/v1/workspaces/" + work.workspaceId() + "/subtasks/" + work.subtaskKey(),
                owner.session(), "");
        assertThat(subtask.get("status").asString()).isEqualTo("IN_PROGRESS");
        assertThat(subtask.get("statusSource").asString()).isEqualTo("AGENT");
        assertThat(subtasks(owner.session(), work)).hasSize(2);
        assertThat(comments(owner.session(), work, "stories/" + work.storyKey())).hasSize(1);
        assertThat(comments(owner.session(), work, "subtasks/" + work.subtaskKey())).hasSize(1);

        // the history names the person who owns the token and says an agent did it
        JsonNode movedEntry = historyEntry(owner.session(), work, "STORY_MOVED");
        assertThat(movedEntry.get("source").asString()).isEqualTo("AGENT");
        assertThat(movedEntry.get("actorId").asString()).isEqualTo(owner.id());
        assertThat(movedEntry.get("actorName").asString()).isEqualTo("U");
        assertThat(historyEntry(owner.session(), work, "SUBTASK_STATUS_CHANGED").get("source").asString()).isEqualTo("AGENT");
    }

    @Test
    void anAgentCreatesAStoryAndRenamesItWithoutTouchingTheRestOfTheStory() throws Exception {
        Account owner = account();
        Work work = work(owner.session());
        McpSyncClient agent = client(personalToken(owner.session(), "WRITE"));
        agent.initialize();

        CallToolResult created = agent.callTool(call("create_story", Map.of(
                "workspaceId", work.workspaceId(), "title", "  Reset the password  ", "description", "As a user, so I can get back in",
                "priority", "HIGH", "storyPoints", 3, "acceptanceCriteria", List.of("It sends an email", "The link expires"))));

        assertThat(created.isError()).as(text(created)).isFalse();
        JsonNode body = json.readTree(text(created));
        String key = body.get("key").asString();
        assertThat(key).isNotEqualTo(work.storyKey());
        assertThat(body.get("title").asString()).isEqualTo("Reset the password");
        assertThat(body.get("columnId").asString()).isEqualTo(work.todoColumn());
        assertThat(body.get("acceptanceCriteria")).hasSize(2);

        String criterionId = body.get("acceptanceCriteria").get(0).get("id").asString();
        agent.callTool(call("set_criterion_done", Map.of(
                "workspaceId", work.workspaceId(), "key", key, "criterionId", criterionId, "done", true)));
        CallToolResult renamed = agent.callTool(call("rename_story", Map.of(
                "workspaceId", work.workspaceId(), "key", key.toLowerCase(), "title", "Reset the password by email")));

        assertThat(renamed.isError()).as(text(renamed)).isFalse();
        JsonNode story = send("GET", work.base() + "/stories/" + key, owner.session(), "");
        assertThat(story.get("title").asString()).isEqualTo("Reset the password by email");
        assertThat(story.get("description").asString()).isEqualTo("As a user, so I can get back in");
        assertThat(story.get("priority").asString()).isEqualTo("HIGH");
        assertThat(story.get("storyPoints").asInt()).isEqualTo(3);
        assertThat(story.get("acceptanceCriteria")).hasSize(2);
        assertThat(story.get("acceptanceCriteria").get(0).get("id").asString()).isEqualTo(criterionId);
        assertThat(story.get("acceptanceCriteria").get(0).get("done").asBoolean()).isTrue();

        JsonNode history = send("GET", work.base() + "/stories/" + key + "/activity", owner.session(), "");
        assertThat(history).extracting(entry -> entry.get("type").asString() + ":" + entry.get("source").asString())
                .contains("STORY_CREATED:AGENT", "STORY_RENAMED:AGENT")
                .doesNotContain("STORY_UPDATED:AGENT");
        JsonNode rename = null;
        for (JsonNode entry : history) {
            if ("STORY_RENAMED".equals(entry.get("type").asString())) {
                rename = entry;
            }
        }
        assertThat(rename).isNotNull();
        assertThat(rename.get("from").asString()).isEqualTo("Reset the password");
        assertThat(rename.get("to").asString()).isEqualTo("Reset the password by email");
        assertThat(send("GET", work.base() + "/stories/" + work.storyKey(), owner.session(), "").get("title").asString())
                .isEqualTo("Login with GitHub");
    }

    @Test
    void aColumnOfTheTeamsOwnIsAValidDestination() throws Exception {
        Account owner = account();
        Work work = work(owner.session());
        send("POST", "/api/v1/workspaces/" + work.workspaceId() + "/board/columns", owner.session(), "{\"name\":\"Analysis\"}");
        JsonNode custom = null;
        for (JsonNode column : board(owner.session(), work)) {
            if ("CUSTOM".equals(column.get("kind").asString())) {
                custom = column;
            }
        }
        assertThat(custom).isNotNull();
        McpSyncClient agent = client(personalToken(owner.session(), "WRITE"));
        agent.initialize();

        JsonNode seen = null;
        for (JsonNode column : json.readTree(text(agent.callTool(call("get_board", Map.of("workspaceId", work.workspaceId()))))).get("columns")) {
            if ("Analysis".equals(column.get("name").asString())) {
                seen = column;
            }
        }
        assertThat(seen).isNotNull();
        assertThat(seen.get("kind").asString()).isEqualTo("CUSTOM");

        CallToolResult moved = agent.callTool(call("move_story", Map.of(
                "workspaceId", work.workspaceId(), "key", work.storyKey(), "columnId", custom.get("id").asString())));

        assertThat(moved.isError()).as(text(moved)).isFalse();
        assertThat(story(owner.session(), work).get("columnId").asString()).isEqualTo(custom.get("id").asString());
    }

    @Test
    void aReadTokenIsRefusedByEveryWriteToolAndNothingChanges() throws Exception {
        Account owner = account();
        Work work = work(owner.session());
        McpSyncClient agent = client(personalToken(owner.session(), "READ"));
        agent.initialize();

        assertEveryWriteToolIsRefused(agent, work, "WRITE");

        assertNothingChanged(owner.session(), work);
    }

    @Test
    void aViewerIsRefusedByEveryWriteToolEvenWithAWriteToken() throws Exception {
        Account owner = account();
        Work work = work(owner.session());
        Account viewer = account();
        jdbc.update("INSERT INTO workspace_members (id, workspace_id, user_id, role, created_at) VALUES (?, ?, ?, ?, now())",
                UUID.randomUUID(), UUID.fromString(work.workspaceId()), UUID.fromString(viewer.id()), "VIEWER");
        McpSyncClient agent = client(personalToken(viewer.session(), "WRITE"));
        agent.initialize();

        assertThat(text(agent.callTool(call("get_board", Map.of("workspaceId", work.workspaceId()))))).contains(work.progressColumn());
        assertEveryWriteToolIsRefused(agent, work, "permission");

        assertNothingChanged(owner.session(), work);
    }

    @Test
    void aBadArgumentComesBackAsAShortToolErrorTheAgentCanReadAndFix() throws Exception {
        Account owner = account();
        Work work = work(owner.session());
        McpSyncClient agent = client(personalToken(owner.session(), "WRITE"));
        agent.initialize();

        CallToolResult blank = agent.callTool(call("create_subtask", Map.of(
                "workspaceId", work.workspaceId(), "storyKey", work.storyKey(), "title", "  ")));
        CallToolResult both = agent.callTool(call("add_comment", Map.of(
                "workspaceId", work.workspaceId(), "storyKey", work.storyKey(), "subtaskKey", work.subtaskKey(), "body", "x")));
        CallToolResult unknown = agent.callTool(call("change_subtask_status", Map.of(
                "workspaceId", work.workspaceId(), "key", "PRU-999", "status", "DONE")));

        assertThat(blank.isError()).isTrue();
        assertThat(text(blank)).contains("Give the title");
        assertThat(both.isError()).isTrue();
        assertThat(text(both)).contains("either storyKey or subtaskKey");
        assertThat(unknown.isError()).isTrue();
        assertThat(text(unknown)).contains("not found");
        assertThat(subtasks(owner.session(), work)).hasSize(1);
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
        assertThat(overview.get("tools")).hasSize(12);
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

    /** A workspace with one story (one open criterion, one subtask), and the ids an agent gets from get_board. */
    private record Work(String workspaceId, String storyKey, String criterionId, String subtaskKey,
                        String todoColumn, String progressColumn) {
        String base() {
            return "/api/v1/workspaces/" + workspaceId;
        }
    }

    private Work work(String session) throws Exception {
        String workspaceId = send("POST", "/api/v1/workspaces", session, "{\"name\":\"Team\"}").get("id").asString();
        String base = "/api/v1/workspaces/" + workspaceId;
        JsonNode story = send("POST", base + "/stories", session,
                "{\"title\":\"Login with GitHub\",\"priority\":\"HIGH\",\"storyPoints\":5,"
                        + "\"acceptanceCriteria\":[{\"text\":\"A GitHub button on the login page\",\"done\":false}]}");
        String storyKey = story.get("key").asString();
        String subtaskKey = send("POST", base + "/stories/" + storyKey + "/subtasks", session,
                "{\"title\":\"Write the callback\"}").get("key").asString();
        String todo = null;
        String progress = null;

        for (JsonNode column : send("GET", base + "/board", session, "").get("columns")) {
            switch (column.get("kind").asString()) {
                case "TODO" -> todo = column.get("id").asString();
                case "IN_PROGRESS" -> progress = column.get("id").asString();
                default -> { }
            }
        }

        String criterionId = send("GET", base + "/stories/" + storyKey, session, "")
                .get("acceptanceCriteria").get(0).get("id").asString();

        return new Work(workspaceId, storyKey, criterionId, subtaskKey, todo, progress);
    }

    private JsonNode story(String session, Work work) throws Exception {
        return send("GET", work.base() + "/stories/" + work.storyKey(), session, "");
    }

    private JsonNode subtasks(String session, Work work) throws Exception {
        return send("GET", work.base() + "/stories/" + work.storyKey() + "/subtasks", session, "");
    }

    private JsonNode comments(String session, Work work, String owner) throws Exception {
        return send("GET", work.base() + "/" + owner + "/comments", session, "");
    }

    private JsonNode board(String session, Work work) throws Exception {
        return send("GET", work.base() + "/board", session, "").get("columns");
    }

    private JsonNode history(String session, Work work) throws Exception {
        return send("GET", work.base() + "/stories/" + work.storyKey() + "/activity", session, "");
    }

    private JsonNode historyEntry(String session, Work work, String type) throws Exception {
        for (JsonNode entry : history(session, work)) {
            if (type.equals(entry.get("type").asString())) {
                return entry;
            }
        }

        throw new AssertionError("The history has no " + type + " entry");
    }

    /** Every write tool answers with a short tool error that says why, instead of an exception or a changed board. */
    private void assertEveryWriteToolIsRefused(McpSyncClient agent, Work work, String reason) {
        Map<String, Map<String, Object>> calls = Map.of(
                "create_story", Map.of("workspaceId", work.workspaceId(), "title", "A new story"),
                "rename_story", Map.of("workspaceId", work.workspaceId(), "key", work.storyKey(), "title", "Renamed"),
                "move_story", Map.of("workspaceId", work.workspaceId(), "key", work.storyKey(), "columnId", work.progressColumn()),
                "set_criterion_done", Map.of("workspaceId", work.workspaceId(), "key", work.storyKey(),
                        "criterionId", work.criterionId(), "done", true),
                "change_subtask_status", Map.of("workspaceId", work.workspaceId(), "key", work.subtaskKey(), "status", "DONE"),
                "create_subtask", Map.of("workspaceId", work.workspaceId(), "storyKey", work.storyKey(), "title", "Another one"),
                "add_comment", Map.of("workspaceId", work.workspaceId(), "storyKey", work.storyKey(), "body", "Hello"));

        calls.forEach((tool, arguments) -> {
            CallToolResult result = agent.callTool(call(tool, arguments));

            assertThat(result.isError()).as(tool).isTrue();
            assertThat(text(result)).as(tool).contains(reason).hasSizeLessThan(200);
        });
    }

    private void assertNothingChanged(String session, Work work) throws Exception {
        JsonNode story = story(session, work);
        assertThat(story.get("title").asString()).isEqualTo("Login with GitHub");
        assertThat(send("GET", work.base() + "/stories", session, "").get("totalItems").asLong()).isEqualTo(1);
        assertThat(story.get("columnId").asString()).isEqualTo(work.todoColumn());
        assertThat(story.get("columnSource").asString()).isEqualTo("USER");
        assertThat(story.get("acceptanceCriteria").get(0).get("done").asBoolean()).isFalse();
        JsonNode subtasks = subtasks(session, work);
        assertThat(subtasks).hasSize(1);
        assertThat(subtasks.get(0).get("status").asString()).isEqualTo("TO_DO");
        assertThat(subtasks.get(0).get("statusSource").asString()).isEqualTo("USER");
        assertThat(comments(session, work, "stories/" + work.storyKey())).isEmpty();
        assertThat(history(session, work)).noneSatisfy(entry -> assertThat(entry.get("source").asString()).isEqualTo("AGENT"));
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

    private record Account(String id, String session) {
    }

    /** A new account, signed in: its id and the access token of a browser session. */
    private Account account() throws Exception {
        String email = UUID.randomUUID() + "@test.dev";
        JsonNode user = send("POST", "/api/v1/auth/register", null,
                "{\"name\":\"U\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}");
        String session = send("POST", "/api/v1/auth/login", null,
                "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}").get("access_token").asString();

        return new Account(user.get("id").asString(), session);
    }

    private String session() throws Exception {
        return account().session();
    }

    private String personalToken(String session) throws Exception {
        return personalToken(session, "READ");
    }

    private String personalToken(String session, String scope) throws Exception {
        return send("POST", "/api/v1/users/me/tokens", session,
                "{\"name\":\"agent\",\"scope\":\"" + scope + "\",\"expiresInDays\":30}").get("token").asString();
    }

    private static CallToolRequest call(String tool, Map<String, Object> arguments) {
        return new CallToolRequest(tool, arguments);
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
