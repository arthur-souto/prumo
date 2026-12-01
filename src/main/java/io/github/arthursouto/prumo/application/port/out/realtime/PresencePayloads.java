package io.github.arthursouto.prumo.application.port.out.realtime;

import io.github.arthursouto.prumo.domain.model.presence.Presence;

import java.util.List;
import java.util.UUID;

/**
 * The payloads of the {@code presence.*} messages. Only what every member may see: id, name, photo and the keys of the
 * open stories. Never an e-mail or a role.
 */
public final class PresencePayloads {

    private PresencePayloads() {
    }

    /** Someone online, in {@code presence.snapshot} and {@code presence.joined}. */
    public record Member(UUID userId, String name, String avatarUrl, List<String> viewing, List<EditingField> editing) {

        public Member(UUID userId, String name, String avatarUrl, List<String> viewing) {
            this(userId, name, avatarUrl, viewing, List.of());
        }

        public static Member of(Presence presence) {
            return new Member(presence.member().userId(), presence.member().name(), presence.member().avatarUrl(), presence.viewing(),
                    fields(presence));
        }
    }

    /** A field of a story that someone is typing in right now. */
    public record EditingField(String storyKey, String field) {
    }

    /** {@code presence.editing}: the fields the person is typing in now, in all their tabs. */
    public record Editing(UUID userId, List<EditingField> editing) {
    }

    private static List<EditingField> fields(Presence presence) {
        return presence.editing().stream().map(editing -> new EditingField(editing.storyKey(), editing.field())).toList();
    }

    /** {@code presence.snapshot}: everyone online except whoever receives it. */
    public record Snapshot(List<Member> members) {
    }

    /** {@code presence.left}. */
    public record Left(UUID userId) {
    }

    /** {@code presence.viewing}: the stories the person has open now, in all their tabs. */
    public record Viewing(UUID userId, List<String> viewing) {
    }

    public static RealtimeMessage snapshot(List<Presence> others) {
        return new RealtimeMessage(RealtimeMessage.PRESENCE_SNAPSHOT, new Snapshot(others.stream().map(Member::of).toList()));
    }

    public static RealtimeMessage joined(Presence presence) {
        return new RealtimeMessage(RealtimeMessage.PRESENCE_JOINED, Member.of(presence));
    }

    public static RealtimeMessage left(UUID userId) {
        return new RealtimeMessage(RealtimeMessage.PRESENCE_LEFT, new Left(userId));
    }

    public static RealtimeMessage editing(Presence presence) {
        return new RealtimeMessage(RealtimeMessage.PRESENCE_EDITING, new Editing(presence.member().userId(), fields(presence)));
    }

    public static RealtimeMessage viewing(Presence presence) {
        return new RealtimeMessage(RealtimeMessage.PRESENCE_VIEWING, new Viewing(presence.member().userId(), presence.viewing()));
    }
}
