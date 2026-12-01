package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.exceptions.InviteRejection;
import io.github.arthursouto.prumo.application.exceptions.InviteUnavailableException;
import io.github.arthursouto.prumo.application.port.in.command.AcceptInviteCommand;
import io.github.arthursouto.prumo.application.port.in.command.CreateInviteCommand;
import io.github.arthursouto.prumo.application.port.in.command.GetInviteByTokenQuery;
import io.github.arthursouto.prumo.application.port.in.command.ListInvitesQuery;
import io.github.arthursouto.prumo.application.port.in.command.ReissueInviteCommand;
import io.github.arthursouto.prumo.application.port.in.command.RevokeInviteCommand;
import io.github.arthursouto.prumo.application.port.in.result.AcceptedInvite;
import io.github.arthursouto.prumo.application.port.in.result.InvitePreview;
import io.github.arthursouto.prumo.application.port.in.result.IssuedInvite;
import io.github.arthursouto.prumo.application.port.out.InviteTokenCodecPort;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceInviteRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.exceptions.ConflictException;
import io.github.arthursouto.prumo.domain.exceptions.ForbiddenException;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.user.Role;
import io.github.arthursouto.prumo.domain.model.user.User;
import io.github.arthursouto.prumo.domain.model.workspace.InviteState;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceInvite;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceMember;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

/**
 * The invite use cases over an in-memory store that applies the same conditional rules as the database adapter, and a
 * clock that tests move forward by hand.
 */
@ExtendWith(MockitoExtension.class)
class InviteServicesTest {

    private static final Duration TTL = Duration.ofDays(7);
    private static final Instant START = Instant.parse("2026-12-01T12:00:00Z");

    @Mock
    private WorkspaceRepositoryPort workspaceRepository;

    @Mock
    private UserRepositoryPort userRepository;

    private final UUID ownerId = UUID.randomUUID();
    private final UUID adminId = UUID.randomUUID();
    private final UUID memberId = UUID.randomUUID();
    private final UUID strangerId = UUID.randomUUID();
    private final Map<UUID, User> users = new HashMap<>();
    private final InMemoryInviteRepository invites = new InMemoryInviteRepository();
    private final FakeCodec codec = new FakeCodec();
    private final MutableClock clock = new MutableClock(START);
    private Workspace workspace;
    private User owner;
    private User newcomer;
    private User other;

    @BeforeEach
    void setUp() {
        owner = user("Owner", "owner@example.com");
        user("Admin", "admin@example.com");
        user("Member", "member@example.com");
        newcomer = user("Ada", "ada@example.com");
        other = user("Eve", "eve@example.com");
        Workspace base = Workspace.create("Acme", "acme", null, owner.getId());
        workspace = Workspace.restore(base.getId(), base.getName(), base.getSlug(), base.getDescription(), null, owner.getId(),
                List.of(base.getMembers().get(0),
                        WorkspaceMember.restore(UUID.randomUUID(), base.getId(), adminId, WorkspaceRole.ADMIN, START),
                        WorkspaceMember.restore(UUID.randomUUID(), base.getId(), memberId, WorkspaceRole.MEMBER, START)),
                base.getCreatedAt(), base.getUpdatedAt());

        lenient().when(workspaceRepository.findById(any(UUID.class))).thenAnswer(invocation ->
                Optional.of(workspace).filter(found -> found.getId().equals(invocation.getArgument(0))));
        lenient().when(userRepository.findById(any(UUID.class))).thenAnswer(invocation -> Optional.ofNullable(users.get(invocation.<UUID>getArgument(0))));
        lenient().when(userRepository.findByEmail(anyString())).thenAnswer(invocation -> users.values().stream()
                .filter(found -> found.getEmail().equals(invocation.getArgument(0)))
                .findFirst());
    }

    private User user(String name, String email) {
        UUID id = switch (name) {
            case "Owner" -> ownerId;
            case "Admin" -> adminId;
            case "Member" -> memberId;
            default -> UUID.randomUUID();
        };
        User user = User.restore(id, name, email, null, Role.USER, null, true, START, START);
        users.put(id, user);
        return user;
    }

    private WorkspaceAccess access() {
        return new WorkspaceAccess(workspaceRepository);
    }

    private InviteViews views() {
        return new InviteViews(userRepository);
    }

    private CreateInviteService create() {
        return new CreateInviteService(access(), invites, userRepository, codec, views(), clock, TTL);
    }

    private ReissueInviteService reissue() {
        return new ReissueInviteService(new InviteAccess(access(), invites), invites, codec, views(), clock, TTL);
    }

    private RevokeInviteService revoke() {
        return new RevokeInviteService(new InviteAccess(access(), invites), invites, clock);
    }

    private GetInviteByTokenService lookup() {
        return new GetInviteByTokenService(new InviteTokens(invites, codec), workspaceRepository, views(), clock);
    }

    private AcceptInviteService accept() {
        return new AcceptInviteService(new InviteTokens(invites, codec), invites, workspaceRepository, userRepository, clock);
    }

    private IssuedInvite invite(String email, WorkspaceRole role) {
        return create().execute(new CreateInviteCommand(adminId, workspace.getId(), email, role));
    }

    private InviteRejection rejectionOf(Runnable action) {
        try {
            action.run();
        } catch (InviteUnavailableException exception) {
            return exception.getReason();
        }
        throw new AssertionError("expected the invite to be refused");
    }

    @Test
    void createReturnsThePlainTokenOnceAndStoresOnlyItsHash() {
        IssuedInvite issued = invite("  Ada@Example.com ", WorkspaceRole.ADMIN);

        WorkspaceInvite stored = invites.findById(issued.invite().id()).orElseThrow();
        assertThat(issued.token()).isEqualTo("token-1");
        assertThat(stored.getTokenHash()).isEqualTo("hash(token-1)");
        assertThat(stored.getEmail()).isEqualTo("ada@example.com");
        assertThat(stored.getRole()).isEqualTo(WorkspaceRole.ADMIN);
        assertThat(stored.getInvitedBy()).isEqualTo(adminId);
        assertThat(stored.getExpiresAt()).isEqualTo(START.plus(TTL));
        assertThat(issued.invite().state()).isEqualTo(InviteState.PENDING);
        assertThat(issued.invite().invitedByName()).isEqualTo("Admin");
        assertThat(issued.toString()).doesNotContain(issued.token());
    }

    @Test
    void aBlankEmailMakesAnInviteForAnyoneWithTheLink() {
        assertThat(invite("   ", WorkspaceRole.MEMBER).invite().email()).isNull();
        assertThat(invite(null, WorkspaceRole.MEMBER).invite().email()).isNull();
    }

    @Test
    void onlyOwnersAndAdminsManageInvites() {
        assertThatThrownBy(() -> create().execute(new CreateInviteCommand(memberId, workspace.getId(), null, WorkspaceRole.MEMBER)))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> create().execute(new CreateInviteCommand(strangerId, workspace.getId(), null, WorkspaceRole.MEMBER)))
                .isInstanceOf(ResourceNotFoundException.class);
        IssuedInvite issued = create().execute(new CreateInviteCommand(ownerId, workspace.getId(), null, WorkspaceRole.MEMBER));
        UUID id = issued.invite().id();

        ListInvitesService list = new ListInvitesService(access(), invites, views(), clock);
        assertThatThrownBy(() -> list.execute(new ListInvitesQuery(memberId, workspace.getId()))).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> reissue().execute(new ReissueInviteCommand(memberId, workspace.getId(), id))).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> revoke().execute(new RevokeInviteCommand(memberId, workspace.getId(), id))).isInstanceOf(ForbiddenException.class);
        assertThat(invites.findById(id).orElseThrow().isOpen()).isTrue();
    }

    @Test
    void ownershipCannotBeInvited() {
        assertThatThrownBy(() -> invite(null, WorkspaceRole.OWNER)).isInstanceOf(BusinessRuleException.class);
        assertThat(invites.rows).isEmpty();
    }

    @Test
    void anEmailOfAMemberOrWithAnOpenInviteIsAConflict() {
        assertThatThrownBy(() -> invite("MEMBER@example.com", WorkspaceRole.MEMBER)).isInstanceOf(ConflictException.class);

        invite("ada@example.com", WorkspaceRole.MEMBER);

        assertThatThrownBy(() -> invite("ada@example.com", WorkspaceRole.ADMIN)).isInstanceOf(ConflictException.class);
        assertThat(invites.rows).hasSize(1);
    }

    @Test
    void aRevokedInviteNoLongerBlocksTheEmail() {
        IssuedInvite first = invite("ada@example.com", WorkspaceRole.MEMBER);
        revoke().execute(new RevokeInviteCommand(adminId, workspace.getId(), first.invite().id()));

        assertThat(invite("ada@example.com", WorkspaceRole.ADMIN).invite().role()).isEqualTo(WorkspaceRole.ADMIN);
    }

    @Test
    void theListShowsOpenInvitesNewestFirstWithExpiredOnesMarked() {
        IssuedInvite old = invite("old@example.com", WorkspaceRole.MEMBER);
        clock.advance(TTL.plusSeconds(1));
        IssuedInvite fresh = invite(null, WorkspaceRole.ADMIN);
        IssuedInvite gone = invite("gone@example.com", WorkspaceRole.MEMBER);
        revoke().execute(new RevokeInviteCommand(adminId, workspace.getId(), gone.invite().id()));

        var listed = new ListInvitesService(access(), invites, views(), clock).execute(new ListInvitesQuery(ownerId, workspace.getId()));

        assertThat(listed).extracting(view -> view.id()).containsExactly(fresh.invite().id(), old.invite().id());
        assertThat(listed).extracting(view -> view.state()).containsExactly(InviteState.PENDING, InviteState.EXPIRED);
    }

    @Test
    void reissueRotatesTheTokenSoTheOldLinkStopsWorking() {
        IssuedInvite issued = invite(null, WorkspaceRole.MEMBER);
        clock.advance(Duration.ofDays(8));

        IssuedInvite renewed = reissue().execute(new ReissueInviteCommand(adminId, workspace.getId(), issued.invite().id()));

        assertThat(renewed.token()).isNotEqualTo(issued.token());
        assertThat(renewed.invite().id()).isEqualTo(issued.invite().id());
        assertThat(renewed.invite().state()).isEqualTo(InviteState.PENDING);
        assertThat(renewed.invite().expiresAt()).isEqualTo(clock.instant().plus(TTL));
        assertThatThrownBy(() -> lookup().execute(new GetInviteByTokenQuery(issued.token()))).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> accept().execute(new AcceptInviteCommand(newcomer.getId(), issued.token())))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(accept().execute(new AcceptInviteCommand(newcomer.getId(), renewed.token())).alreadyMember()).isFalse();
    }

    @Test
    void anInviteOfAnotherWorkspaceIsNotFound() {
        IssuedInvite issued = invite(null, WorkspaceRole.MEMBER);
        UUID elsewhere = UUID.randomUUID();

        assertThatThrownBy(() -> reissue().execute(new ReissueInviteCommand(adminId, elsewhere, issued.invite().id())))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> revoke().execute(new RevokeInviteCommand(adminId, workspace.getId(), UUID.randomUUID())))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void aUsedOrRevokedInviteCannotBeReissuedOrRevokedAgain() {
        IssuedInvite used = invite(null, WorkspaceRole.MEMBER);
        accept().execute(new AcceptInviteCommand(newcomer.getId(), used.token()));
        IssuedInvite revoked = invite(null, WorkspaceRole.MEMBER);
        revoke().execute(new RevokeInviteCommand(adminId, workspace.getId(), revoked.invite().id()));

        assertThatThrownBy(() -> reissue().execute(new ReissueInviteCommand(adminId, workspace.getId(), used.invite().id())))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> revoke().execute(new RevokeInviteCommand(adminId, workspace.getId(), revoked.invite().id())))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void theLookupShowsTheMinimumForEveryStateAndA404ForAnythingElse() {
        IssuedInvite issued = invite("ada@example.com", WorkspaceRole.ADMIN);

        InvitePreview preview = lookup().execute(new GetInviteByTokenQuery(issued.token()));

        assertThat(preview).isEqualTo(new InvitePreview("Acme", WorkspaceRole.ADMIN, "Admin", InviteState.PENDING, START.plus(TTL)));
        clock.advance(TTL);
        assertThat(lookup().execute(new GetInviteByTokenQuery(issued.token())).state()).isEqualTo(InviteState.EXPIRED);
        for (String token : new String[]{"nope", "", "  ", null}) {
            assertThatThrownBy(() -> lookup().execute(new GetInviteByTokenQuery(token)))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessage("Invite not found");
        }
    }

    @Test
    void acceptingJoinsTheWorkspaceWithTheChosenRoleAndUsesTheInvite() {
        IssuedInvite issued = invite("ada@example.com", WorkspaceRole.ADMIN);
        clock.advance(Duration.ofHours(1));

        AcceptedInvite accepted = accept().execute(new AcceptInviteCommand(newcomer.getId(), issued.token()));

        assertThat(accepted).isEqualTo(new AcceptedInvite(workspace.getId(), WorkspaceRole.ADMIN, false));
        assertThat(invites.members).singleElement().satisfies(member -> {
            assertThat(member.getUserId()).isEqualTo(newcomer.getId());
            assertThat(member.getRole()).isEqualTo(WorkspaceRole.ADMIN);
            assertThat(member.getCreatedAt()).isEqualTo(clock.instant());
        });
        WorkspaceInvite stored = invites.findById(issued.invite().id()).orElseThrow();
        assertThat(stored.getAcceptedBy()).isEqualTo(newcomer.getId());
        assertThat(stored.getAcceptedAt()).isEqualTo(clock.instant());
        assertThat(lookup().execute(new GetInviteByTokenQuery(issued.token())).state()).isEqualTo(InviteState.ACCEPTED);
    }

    @Test
    void anExpiredRevokedOrUsedInviteSaysWhy() {
        IssuedInvite expired = invite(null, WorkspaceRole.MEMBER);
        IssuedInvite revoked = invite(null, WorkspaceRole.MEMBER);
        revoke().execute(new RevokeInviteCommand(adminId, workspace.getId(), revoked.invite().id()));
        IssuedInvite used = invite(null, WorkspaceRole.MEMBER);
        accept().execute(new AcceptInviteCommand(other.getId(), used.token()));
        clock.advance(TTL);

        assertThat(rejectionOf(() -> accept().execute(new AcceptInviteCommand(newcomer.getId(), expired.token())))).isEqualTo(InviteRejection.EXPIRED);
        assertThat(rejectionOf(() -> accept().execute(new AcceptInviteCommand(newcomer.getId(), revoked.token())))).isEqualTo(InviteRejection.REVOKED);
        assertThat(rejectionOf(() -> accept().execute(new AcceptInviteCommand(newcomer.getId(), used.token())))).isEqualTo(InviteRejection.ALREADY_USED);
        assertThat(invites.members).hasSize(1);
    }

    @Test
    void anInviteForAnotherEmailIsRefusedAndStaysOpen() {
        IssuedInvite issued = invite("ada@example.com", WorkspaceRole.MEMBER);

        assertThat(rejectionOf(() -> accept().execute(new AcceptInviteCommand(other.getId(), issued.token()))))
                .isEqualTo(InviteRejection.EMAIL_MISMATCH);
        assertThat(invites.members).isEmpty();
        assertThat(invites.findById(issued.invite().id()).orElseThrow().isOpen()).isTrue();
    }

    @Test
    void aMemberAcceptingKeepsTheirRoleAndLeavesTheInviteUnused() {
        IssuedInvite issued = invite(null, WorkspaceRole.ADMIN);

        AcceptedInvite accepted = accept().execute(new AcceptInviteCommand(memberId, issued.token()));

        assertThat(accepted).isEqualTo(new AcceptedInvite(workspace.getId(), WorkspaceRole.MEMBER, true));
        assertThat(invites.members).isEmpty();
        assertThat(invites.findById(issued.invite().id()).orElseThrow().isOpen()).isTrue();
    }

    @Test
    void whenAnotherAcceptanceWinsTheRaceTheLoserIsToldItWasUsed() {
        IssuedInvite issued = invite(null, WorkspaceRole.MEMBER);
        invites.beforeAccept = () -> invites.acceptBehindTheScenes(issued.invite().id(), other.getId(), clock.instant());

        assertThat(rejectionOf(() -> accept().execute(new AcceptInviteCommand(newcomer.getId(), issued.token()))))
                .isEqualTo(InviteRejection.ALREADY_USED);
        assertThat(invites.members).isEmpty();
    }

    @Test
    void whenTheLinkIsRenewedDuringAnAcceptanceTheOldTokenIsNotFound() {
        IssuedInvite issued = invite(null, WorkspaceRole.MEMBER);
        invites.beforeAccept = () -> reissue().execute(new ReissueInviteCommand(adminId, workspace.getId(), issued.invite().id()));

        assertThatThrownBy(() -> accept().execute(new AcceptInviteCommand(newcomer.getId(), issued.token())))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(invites.members).isEmpty();
    }

    static final class FakeCodec implements InviteTokenCodecPort {

        private int counter;

        @Override
        public String generate() {
            return "token-" + ++counter;
        }

        @Override
        public String hash(String rawToken) {
            return "hash(" + rawToken + ")";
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
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    /** Copies on the way in and out, like a database, and applies the adapter's conditions on every change. */
    static final class InMemoryInviteRepository implements WorkspaceInviteRepositoryPort {

        final Map<UUID, WorkspaceInvite> rows = new LinkedHashMap<>();
        final List<WorkspaceMember> members = new ArrayList<>();
        Runnable beforeAccept = () -> {
        };

        private static WorkspaceInvite copy(WorkspaceInvite invite) {
            return WorkspaceInvite.restore(invite.getId(), invite.getWorkspaceId(), invite.getEmail(), invite.getRole(), invite.getTokenHash(),
                    invite.getInvitedBy(), invite.getCreatedAt(), invite.getExpiresAt(), invite.getAcceptedAt(), invite.getAcceptedBy(),
                    invite.getRevokedAt());
        }

        void acceptBehindTheScenes(UUID id, UUID userId, Instant at) {
            WorkspaceInvite row = rows.get(id);
            rows.put(id, WorkspaceInvite.restore(row.getId(), row.getWorkspaceId(), row.getEmail(), row.getRole(), row.getTokenHash(),
                    row.getInvitedBy(), row.getCreatedAt(), row.getExpiresAt(), at, userId, null));
        }

        @Override
        public WorkspaceInvite save(WorkspaceInvite invite) {
            rows.put(invite.getId(), copy(invite));
            return copy(invite);
        }

        @Override
        public Optional<WorkspaceInvite> findById(UUID id) {
            return Optional.ofNullable(rows.get(id)).map(InMemoryInviteRepository::copy);
        }

        @Override
        public Optional<WorkspaceInvite> findByTokenHash(String tokenHash) {
            return rows.values().stream().filter(row -> row.getTokenHash().equals(tokenHash)).findFirst().map(InMemoryInviteRepository::copy);
        }

        @Override
        public List<WorkspaceInvite> findOpenByWorkspaceId(UUID workspaceId) {
            return rows.values().stream()
                    .filter(row -> row.getWorkspaceId().equals(workspaceId) && row.isOpen())
                    .sorted(Comparator.comparing(WorkspaceInvite::getCreatedAt).reversed())
                    .map(InMemoryInviteRepository::copy)
                    .toList();
        }

        @Override
        public boolean existsOpenForEmail(UUID workspaceId, String email) {
            return rows.values().stream().anyMatch(row -> row.getWorkspaceId().equals(workspaceId) && row.isOpen() && email.equals(row.getEmail()));
        }

        @Override
        public boolean accept(WorkspaceInvite accepted, WorkspaceMember member) {
            Runnable hook = beforeAccept;
            beforeAccept = () -> {
            };
            hook.run();
            WorkspaceInvite row = rows.get(accepted.getId());

            if (row == null || !row.isOpen() || !row.getTokenHash().equals(accepted.getTokenHash())
                    || !row.getExpiresAt().isAfter(accepted.getAcceptedAt())) {
                return false;
            }

            rows.put(row.getId(), copy(accepted));
            members.add(member);
            return true;
        }

        @Override
        public boolean revoke(WorkspaceInvite revoked) {
            WorkspaceInvite row = rows.get(revoked.getId());
            if (row == null || !row.isOpen()) {
                return false;
            }

            rows.put(row.getId(), copy(revoked));
            return true;
        }

        @Override
        public boolean reissue(WorkspaceInvite reissued) {
            WorkspaceInvite row = rows.get(reissued.getId());
            if (row == null || !row.isOpen()) {
                return false;
            }

            rows.put(row.getId(), copy(reissued));
            return true;
        }
    }
}
