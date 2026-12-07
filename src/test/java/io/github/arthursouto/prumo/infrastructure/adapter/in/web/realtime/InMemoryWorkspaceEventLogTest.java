package io.github.arthursouto.prumo.infrastructure.adapter.in.web.realtime;

import io.github.arthursouto.prumo.application.port.out.realtime.BoardPayloads;
import io.github.arthursouto.prumo.application.port.out.realtime.EventActor;
import io.github.arthursouto.prumo.application.port.out.realtime.EventPosition;
import io.github.arthursouto.prumo.application.port.out.realtime.LatePayload;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeMessage;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeStream;
import io.github.arthursouto.prumo.application.port.out.realtime.WorkspaceEvent;
import io.github.arthursouto.prumo.domain.model.story.ChangeSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryWorkspaceEventLogTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-01T12:00:00Z"));
    private final UUID workspace = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final Recorder registry = new Recorder();

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    /** A registry that keeps what the log hands it, in the order it was handed. */
    static final class Recorder extends SseEmitterRegistry {

        final List<String> delivered = Collections.synchronizedList(new ArrayList<>());
        final List<UUID> workspaces = Collections.synchronizedList(new ArrayList<>());

        Recorder() {
            super(JsonMapper.builder().build(), Clock.systemUTC(), 10, 10, (workspaceId, userId, sessionId) -> {
            });
        }

        /** What went to one stream, in order: a message's type, or the serialised event. */
        final List<String> toStream = Collections.synchronizedList(new ArrayList<>());

        @Override
        void deliverSerialized(UUID workspaceId, String json) {
            workspaces.add(workspaceId);
            delivered.add(json);
        }

        @Override
        public void send(RealtimeStream stream, RealtimeMessage message) {
            toStream.add(message.type() + " " + JsonMapper.builder().build().writeValueAsString(message.payload()));
        }

        @Override
        void sendSerialized(RealtimeStream target, String json) {
            toStream.add(json);
        }
    }

    static final class MutableClock extends Clock {

        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private InMemoryWorkspaceEventLog log(int bufferSize, int maxBufferChars, int maxEventChars) {
        return log(bufferSize, maxBufferChars, maxEventChars, 200);
    }

    private InMemoryWorkspaceEventLog log(int bufferSize, int maxBufferChars, int maxEventChars, int maxReplay) {
        return new InMemoryWorkspaceEventLog(registry, jsonMapper, clock, "epoch-1", bufferSize, maxBufferChars, Duration.ofMinutes(10),
                maxEventChars, maxReplay);
    }

    /** Joins with a stream that sends a marker as its snapshot, and returns what the stream got. */
    private List<String> join(InMemoryWorkspaceEventLog log, EventPosition from) {
        registry.toStream.clear();
        RealtimeStream stream = new RealtimeStream(UUID.randomUUID());
        RealtimeStream joined = log.join(workspace, from, () -> {
            registry.toStream.add("snapshot");
            return stream;
        });
        assertThat(joined).isEqualTo(stream);
        return List.copyOf(registry.toStream);
    }

    private JsonNode sync(List<String> sent) {
        String line = sent.get(1);
        assertThat(line).startsWith("workspace.sync ");
        return jsonMapper.readTree(line.substring("workspace.sync ".length()));
    }

    private List<Long> replayed(List<String> sent) {
        return sent.subList(2, sent.size()).stream().map(json -> jsonMapper.readTree(json).get("version").asLong()).toList();
    }

    private void publish(InMemoryWorkspaceEventLog log, int count) {
        for (int i = 0; i < count; i++) {
            log.publish(workspace, List.of(moved(ChangeSource.USER)));
        }
    }

    private WorkspaceEvent moved(ChangeSource source) {
        return new WorkspaceEvent(BoardPayloads.STORY_UPDATED, new EventActor(source == ChangeSource.USER ? userId : null, source),
                new BoardPayloads.StoryChanged(UUID.randomUUID(), "PRU-1", List.of("title")));
    }

    private JsonNode json(int index) {
        return jsonMapper.readTree(registry.delivered.get(index));
    }

    private void inRequestWith(String header) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (header != null) {
            request.addHeader(RequestOrigin.HEADER, header);
        }
        AtomicReference<Exception> failure = new AtomicReference<>();
        try {
            new RequestOrigin.Filter().doFilter(request, new MockHttpServletResponse(), (req, res) -> { });
        } catch (Exception exception) {
            failure.set(exception);
        }
        assertThat(failure.get()).isNull();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @Test
    void eachEventGetsTheNextVersionOfItsWorkspaceWithTheCommonHeader() {
        InMemoryWorkspaceEventLog log = log(100, 1_000_000, 32_768);
        UUID other = UUID.randomUUID();

        log.publish(workspace, List.of(moved(ChangeSource.USER), moved(ChangeSource.USER)));
        log.publish(other, List.of(moved(ChangeSource.USER)));
        log.publish(workspace, List.of(moved(ChangeSource.USER)));

        assertThat(registry.workspaces).containsExactly(workspace, workspace, other, workspace);
        assertThat(List.of(json(0), json(1), json(3))).extracting(node -> node.get("version").asLong()).containsExactly(1L, 2L, 3L);
        assertThat(json(2).get("version").asLong()).isEqualTo(1L);
        JsonNode first = json(0);
        assertThat(first.get("type").asString()).isEqualTo("story.updated");
        assertThat(first.get("epoch").asString()).isEqualTo("epoch-1");
        assertThat(first.get("at").isNull()).isFalse();
        assertThat(first.get("actor").get("userId").asString()).isEqualTo(userId.toString());
        assertThat(first.get("actor").get("source").asString()).isEqualTo("USER");
        assertThat(first.get("payload").get("key").asString()).isEqualTo("PRU-1");
        assertThat(log.position(workspace)).isEqualTo(new EventPosition("epoch-1", 3));
        assertThat(log.position(UUID.randomUUID())).isEqualTo(new EventPosition("epoch-1", 0));
    }

    @Test
    void anAgentChangeReachesEveryTabIncludingTheOwnersOwn() {
        InMemoryWorkspaceEventLog log = log(100, 1_000_000, 32_768);

        inRequestWith(UUID.randomUUID().toString());
        log.publish(workspace, List.of(moved(ChangeSource.AGENT)));

        assertThat(json(0).get("actor").get("source").asString()).isEqualTo("AGENT");
        assertThat(json(0).get("origin").isNull()).isTrue();
    }

    @Test
    void theOriginIsTheValidTabOfTheRequestAndNeverStampedOnGithubChanges() {
        InMemoryWorkspaceEventLog log = log(100, 1_000_000, 32_768);
        UUID tab = UUID.randomUUID();

        inRequestWith(tab.toString());
        log.publish(workspace, List.of(moved(ChangeSource.USER), moved(ChangeSource.GITHUB)));
        inRequestWith("not-a-uuid<script>");
        log.publish(workspace, List.of(moved(ChangeSource.USER)));
        RequestContextHolder.resetRequestAttributes();
        log.publish(workspace, List.of(moved(ChangeSource.USER)));

        assertThat(json(0).get("origin").asString()).isEqualTo(tab.toString());
        assertThat(json(1).get("origin").isNull()).isTrue();
        assertThat(json(1).get("actor").get("userId").isNull()).isTrue();
        assertThat(json(2).get("origin").isNull()).isTrue();
        assertThat(json(3).get("origin").isNull()).isTrue();
        assertThat(String.join("", registry.delivered)).doesNotContain("script");
    }

    @Test
    void anEventPastTheSizeLimitGoesCompactOrAsABoardReload() {
        InMemoryWorkspaceEventLog log = log(100, 1_000_000, 600);
        String body = "x".repeat(1_000);
        UUID commentId = UUID.randomUUID();
        EventActor actor = new EventActor(userId, ChangeSource.USER);

        log.publish(workspace, List.of(
                new WorkspaceEvent(BoardPayloads.COMMENT_CREATED, actor, new BoardPayloads.CommentChanged(commentId, "PRU-1", null,
                        new BoardPayloads.CommentData(commentId, userId, "Ana", null, null, body, Instant.EPOCH, null)),
                        new BoardPayloads.CommentChanged(commentId, "PRU-1", null, null)),
                new WorkspaceEvent(BoardPayloads.STORY_UPDATED, actor, new BoardPayloads.StoryChanged(commentId, body, List.of()))));

        assertThat(json(0).get("type").asString()).isEqualTo("comment.created");
        assertThat(json(0).get("payload").get("comment").isNull()).isTrue();
        assertThat(json(1).get("type").asString()).isEqualTo("board.changed");
        assertThat(json(1).get("payload").get("reason").asString()).isEqualTo("too-large");
        assertThat(json(1).get("version").asLong()).isEqualTo(2L);
        assertThat(registry.delivered).allSatisfy(message -> assertThat(message.length()).isLessThanOrEqualTo(600));
    }

    @Test
    void theBufferKeepsAtMostItsSizeItsCharactersAndItsRetentionButTheVersionGoesOn() {
        InMemoryWorkspaceEventLog bySize = log(3, 1_000_000, 32_768);
        for (int i = 0; i < 5; i++) {
            bySize.publish(workspace, List.of(moved(ChangeSource.USER)));
        }
        assertThat(bySize.buffered(workspace)).isEqualTo(3);

        InMemoryWorkspaceEventLog byChars = log(100, registry.delivered.get(0).length() * 2 + 10, 32_768);
        UUID other = UUID.randomUUID();
        for (int i = 0; i < 5; i++) {
            byChars.publish(other, List.of(moved(ChangeSource.USER)));
        }
        assertThat(byChars.buffered(other)).isEqualTo(2);

        clock.advance(Duration.ofMinutes(11));
        bySize.prune();
        assertThat(bySize.buffered(workspace)).isZero();
        bySize.publish(workspace, List.of(moved(ChangeSource.USER)));
        assertThat(bySize.position(workspace).version()).isEqualTo(6);
    }

    @Test
    void concurrentPublishersNeverInterleaveAndEveryStreamGetsTheVersionsInOrder() throws InterruptedException {
        InMemoryWorkspaceEventLog log = log(10_000, 100_000_000, 32_768);
        int threads = 8;
        int perThread = 200;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);

        for (int t = 0; t < threads; t++) {
            pool.execute(() -> {
                try {
                    start.await();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
                for (int i = 0; i < perThread; i++) {
                    // a batch of two must stay together
                    log.publish(workspace, List.of(moved(ChangeSource.USER), moved(ChangeSource.GITHUB)));
                }
            });
        }
        start.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).isTrue();

        List<JsonNode> messages = registry.delivered.stream().map(jsonMapper::readTree).toList();
        assertThat(messages).hasSize(threads * perThread * 2);
        for (int index = 0; index < messages.size(); index++) {
            assertThat(messages.get(index).get("version").asLong()).isEqualTo(index + 1L);
            assertThat(messages.get(index).get("actor").get("source").asString()).isEqualTo(index % 2 == 0 ? "USER" : "GITHUB");
        }
        assertThat(log.position(workspace).version()).isEqualTo(threads * perThread * 2L);
    }

    @Test
    void aLatePayloadIsBuiltUnderTheSequencerInVersionOrder() {
        InMemoryWorkspaceEventLog log = log(100, 1_000_000, 32_768);
        List<Long> seenAt = new ArrayList<>();
        LatePayload payload = () -> {
            // it runs while the workspace's version is being assigned: the version it will get is the next one
            seenAt.add(log.position(workspace).version() + 1);
            return new BoardPayloads.StoryChanged(UUID.randomUUID(), "PRU-1", List.of("late"));
        };
        EventActor actor = new EventActor(userId, ChangeSource.USER);

        log.publish(workspace, List.of(new WorkspaceEvent(BoardPayloads.STORY_UPDATED, actor, payload),
                new WorkspaceEvent(BoardPayloads.STORY_UPDATED, actor, payload)));

        assertThat(seenAt).containsExactly(1L, 2L);
        assertThat(json(0).get("payload").get("changed").get(0).asString()).isEqualTo("late");
        assertThat(json(1).get("version").asLong()).isEqualTo(2L);
    }

    @Test
    void aStreamJoinsWithItsSnapshotThenTheSyncThenWhatItMissed() {
        InMemoryWorkspaceEventLog log = log(100, 1_000_000, 32_768);
        publish(log, 5);

        List<String> fresh = join(log, null);
        assertThat(fresh.getFirst()).isEqualTo("snapshot");
        assertThat(sync(fresh).get("epoch").asString()).isEqualTo("epoch-1");
        assertThat(sync(fresh).get("version").asLong()).isEqualTo(5L);
        assertThat(sync(fresh).get("resync").asBoolean()).isFalse();
        assertThat(sync(fresh).get("replayed").asInt()).isZero();
        assertThat(fresh).hasSize(2);

        List<String> behind = join(log, new EventPosition("epoch-1", 2));
        assertThat(sync(behind).get("resync").asBoolean()).isFalse();
        assertThat(sync(behind).get("replayed").asInt()).isEqualTo(3);
        assertThat(replayed(behind)).containsExactly(3L, 4L, 5L);

        List<String> upToDate = join(log, new EventPosition("epoch-1", 5));
        assertThat(sync(upToDate).get("resync").asBoolean()).isFalse();
        assertThat(upToDate).hasSize(2);
    }

    @Test
    void aTabThatCannotCatchUpIsToldToResync() {
        InMemoryWorkspaceEventLog log = log(3, 1_000_000, 32_768, 4);
        publish(log, 6);

        // another epoch (a restart), a position past the log's, a gap the buffer no longer covers, too many missing
        assertThat(sync(join(log, new EventPosition("epoch-0", 5))).get("resync").asBoolean()).isTrue();
        assertThat(sync(join(log, new EventPosition("epoch-1", 7))).get("resync").asBoolean()).isTrue();
        assertThat(sync(join(log, new EventPosition("epoch-1", 2))).get("resync").asBoolean()).isTrue();
        assertThat(sync(join(log, new EventPosition("epoch-1", 3))).get("replayed").asInt()).isEqualTo(3);

        InMemoryWorkspaceEventLog bounded = log(100, 1_000_000, 32_768, 4);
        publish(bounded, 10);
        List<String> tooFar = join(bounded, new EventPosition("epoch-1", 5));
        assertThat(sync(tooFar).get("resync").asBoolean()).isTrue();
        assertThat(sync(tooFar).get("replayed").asInt()).isZero();
        assertThat(tooFar).hasSize(2);
        assertThat(replayed(join(bounded, new EventPosition("epoch-1", 6)))).containsExactly(7L, 8L, 9L, 10L);
    }

    @Test
    void anEventPublishedWhileAStreamJoinsComesAfterItsReplay() throws InterruptedException {
        InMemoryWorkspaceEventLog log = log(100, 1_000_000, 32_768);
        publish(log, 2);
        CountDownLatch opening = new CountDownLatch(1);
        CountDownLatch publishing = new CountDownLatch(1);
        Thread publisher = Thread.ofVirtual().start(() -> {
            try {
                opening.await();
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            publishing.countDown();
            publish(log, 1);
        });

        registry.toStream.clear();
        log.join(workspace, new EventPosition("epoch-1", 1), () -> {
            opening.countDown();
            try {
                // the publisher is running, but must wait for the join to finish
                publishing.await();
                Thread.sleep(50);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            registry.toStream.add("snapshot");
            return new RealtimeStream(UUID.randomUUID());
        });
        publisher.join();

        List<String> sent = List.copyOf(registry.toStream);
        assertThat(sync(sent).get("version").asLong()).isEqualTo(2L);
        assertThat(replayed(sent)).containsExactly(2L);
        assertThat(log.position(workspace).version()).isEqualTo(3L);
        assertThat(jsonMapper.readTree(registry.delivered.getLast()).get("version").asLong()).isEqualTo(3L);
    }
}
