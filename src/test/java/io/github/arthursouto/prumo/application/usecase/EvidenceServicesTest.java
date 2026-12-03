package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.domain.model.story.Subtask;
import io.github.arthursouto.prumo.application.port.out.SubtaskRepositoryPort;
import io.github.arthursouto.prumo.application.exceptions.EvidenceRejectedException;
import io.github.arthursouto.prumo.application.exceptions.EvidenceRejection;
import io.github.arthursouto.prumo.application.port.in.command.ChecklistInput;
import io.github.arthursouto.prumo.application.port.in.command.DeleteEvidenceCommand;
import io.github.arthursouto.prumo.application.port.in.command.DeleteStoryCommand;
import io.github.arthursouto.prumo.application.port.in.command.GetEvidenceContentQuery;
import io.github.arthursouto.prumo.application.port.in.command.GetEvidenceQuery;
import io.github.arthursouto.prumo.application.port.in.command.LinkEvidenceCommand;
import io.github.arthursouto.prumo.application.port.in.command.ListEvidencesQuery;
import io.github.arthursouto.prumo.application.port.in.command.UpdateStoryCommand;
import io.github.arthursouto.prumo.application.port.in.command.UploadEvidenceCommand;
import io.github.arthursouto.prumo.application.port.in.result.EvidenceContent;
import io.github.arthursouto.prumo.application.port.in.result.EvidenceView;
import io.github.arthursouto.prumo.application.port.out.ActivityRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.ImageOptimizerPort;
import io.github.arthursouto.prumo.application.port.out.MediaTypeDetectorPort;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.result.OptimizedImage;
import io.github.arthursouto.prumo.domain.exceptions.ForbiddenException;
import io.github.arthursouto.prumo.domain.exceptions.PermissionDeniedException;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.activity.Activity;
import io.github.arthursouto.prumo.domain.model.activity.ActivityType;
import io.github.arthursouto.prumo.domain.model.board.Board;
import io.github.arthursouto.prumo.domain.model.board.ColumnKind;
import io.github.arthursouto.prumo.domain.model.evidence.Evidence;
import io.github.arthursouto.prumo.domain.model.story.ChecklistItem;
import io.github.arthursouto.prumo.domain.model.story.StoryPriority;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.github.arthursouto.prumo.domain.model.user.User;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceMember;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The evidence use cases with an in-memory storage: none of them touches the disk, so the rules here hold for any
 * storage driver.
 */
@ExtendWith(MockitoExtension.class)
class EvidenceServicesTest {

    private static final long MAX_SIZE = 64;
    private static final byte[] PNG_MAGIC = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'};

    @Mock
    private WorkspaceRepositoryPort workspaceRepository;

    @Mock
    private StoryRepositoryPort storyRepository;

    @Mock
    private UserRepositoryPort userRepository;

    @Mock
    private SubtaskRepositoryPort subtaskRepository;

    @Mock
    private ActivityRepositoryPort activityRepository;

    private final UUID ownerId = UUID.randomUUID();
    private final UUID memberId = UUID.randomUUID();
    private final UUID adminId = UUID.randomUUID();
    private final UUID otherMemberId = UUID.randomUUID();
    private final UUID strangerId = UUID.randomUUID();
    private final InMemoryEvidenceRepository evidenceRepository = new InMemoryEvidenceRepository();
    private InMemoryEvidenceStorage storage = new InMemoryEvidenceStorage();
    private final MediaTypeDetectorPort detector = head -> {
        if (head.length >= 8 && Arrays.equals(Arrays.copyOf(head, 8), PNG_MAGIC)) return Optional.of("image/png");
        if (new String(head, StandardCharsets.US_ASCII).startsWith("GIF8")) return Optional.of("image/gif");
        return Optional.empty();
    };
    private ImageOptimizerPort optimizer = (content, contentType) -> Optional.empty();
    private Workspace workspace;
    private UserStory story;
    private UserStory otherStory;
    private ChecklistItem criterion;
    private ChecklistItem secondCriterion;
    private WorkspaceAccess access;
    private StoryLookup stories;
    private EvidenceAccess evidences;
    private EvidenceAuthors authors;
    private EvidenceSubtasks evidenceSubtasks;
    private SubtaskLookup subtasks;
    private ActivityLog activity;

    @BeforeEach
    void setUp() {
        workspace = withMembers(BoardFixtures.workspaceWithMember(ownerId, memberId), Map.of(adminId, WorkspaceRole.ADMIN, otherMemberId, WorkspaceRole.MEMBER));
        Board board = BoardFixtures.boardFor(workspace);
        UUID column = BoardFixtures.column(board, ColumnKind.TODO).getId();
        criterion = ChecklistItem.create("Shows an error on a wrong password", false);
        secondCriterion = ChecklistItem.create("Remembers the email", false);
        story = UserStory.create(workspace.getId(), 1, "PRU-1", "Login", null, StoryPriority.MEDIUM, null, column, "a",
                List.of(), List.of(criterion, secondCriterion));
        otherStory = UserStory.create(workspace.getId(), 2, "PRU-2", "Other", null, StoryPriority.MEDIUM, null, column, "b",
                List.of(), List.of(ChecklistItem.create("Somewhere else", false)));

        lenient().when(workspaceRepository.findById(workspace.getId())).thenReturn(Optional.of(workspace));
        lenient().when(storyRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-1")).thenReturn(Optional.of(story));
        lenient().when(storyRepository.findById(story.getId())).thenReturn(Optional.of(story));
        lenient().when(userRepository.findById(memberId)).thenReturn(Optional.of(User.registerExternal("Ada", "ada@example.com", null)));

        access = new WorkspaceAccess(workspaceRepository);
        stories = new StoryLookup(access, storyRepository);
        evidences = new EvidenceAccess(access, evidenceRepository);
        evidenceSubtasks = new EvidenceSubtasks(subtaskRepository);
        subtasks = new SubtaskLookup(access, subtaskRepository, storyRepository);
        authors = new EvidenceAuthors(userRepository, access, evidenceSubtasks);
        activity = new ActivityLog(activityRepository);
    }

    private static Workspace withMembers(Workspace base, Map<UUID, WorkspaceRole> roles) {
        List<WorkspaceMember> members = new ArrayList<>(base.getMembers());
        roles.forEach((userId, role) -> members.add(WorkspaceMember.restore(UUID.randomUUID(), base.getId(), userId, role, Instant.now())));

        return Workspace.restore(base.getId(), base.getName(), base.getSlug(), base.getDescription(), null, base.getOwnerId(), members,
                base.getCreatedAt(), base.getUpdatedAt());
    }

    private UploadEvidenceService upload() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-30T12:00:00Z"), ZoneOffset.UTC);
        return new UploadEvidenceService(stories, subtasks, evidenceRepository, storage, detector, optimizer, new EvidenceKeys(clock), authors, activity, MAX_SIZE);
    }

    private static byte[] png(int size) {
        byte[] bytes = new byte[size];
        System.arraycopy(PNG_MAGIC, 0, bytes, 0, PNG_MAGIC.length);
        return bytes;
    }

    private EvidenceView uploaded(UUID userId, UUID criterionId) {
        return upload().execute(new UploadEvidenceCommand(userId, workspace.getId(), "PRU-1", null, criterionId, new ByteArrayInputStream(png(20))));
    }

    private List<Activity> history() {
        ArgumentCaptor<Activity> saved = ArgumentCaptor.forClass(Activity.class);
        verify(activityRepository, atLeast(0)).save(saved.capture());
        return saved.getAllValues();
    }

    private Subtask subtask() {
        Subtask subtask = Subtask.create(story.getId(), workspace.getId(), 7, "PRU-7", "Wire the form", null, 0);
        lenient().when(subtaskRepository.findByWorkspaceIdAndKey(workspace.getId(), "PRU-7")).thenReturn(Optional.of(subtask));
        lenient().when(subtaskRepository.findAllByIds(Set.of(subtask.getId()))).thenReturn(List.of(subtask));
        return subtask;
    }

    private EvidenceView uploadedToSubtask(UUID userId, UUID criterionId) {
        return upload().execute(new UploadEvidenceCommand(userId, workspace.getId(), null, "pru-7", criterionId, new ByteArrayInputStream(png(20))));
    }

    @Test
    void anUploadToASubtaskBelongsToItsStoryAndToTheSubtaskHistory() {
        Subtask subtask = subtask();

        EvidenceView view = uploadedToSubtask(memberId, criterion.id());

        assertThat(view.subtaskKey()).isEqualTo("PRU-7");
        assertThat(view.evidence().getStoryId()).isEqualTo(story.getId());
        assertThat(view.evidence().getSubtaskId()).isEqualTo(subtask.getId());
        assertThat(view.evidence().getCriterionId()).isEqualTo(criterion.id());
        assertThat(history()).singleElement().satisfies(entry -> assertThat(entry.subtaskKey()).isEqualTo("PRU-7"));
    }

    @Test
    void theSubtaskListsOnlyItsOwnEvidencesAndTheStoryListsThemAll() {
        subtask();
        EvidenceView ofStory = uploaded(memberId, null);
        EvidenceView ofSubtask = uploadedToSubtask(memberId, null);
        ListEvidencesService list = new ListEvidencesService(stories, subtasks, evidenceRepository, authors);

        assertThat(list.execute(new ListEvidencesQuery(memberId, workspace.getId(), null, "PRU-7")))
                .extracting(view -> view.evidence().getId())
                .containsExactly(ofSubtask.evidence().getId());
        assertThat(list.execute(new ListEvidencesQuery(memberId, workspace.getId(), "PRU-1", null)))
                .extracting(view -> view.evidence().getId(), EvidenceView::subtaskKey)
                .containsExactly(tuple(ofStory.evidence().getId(), null), tuple(ofSubtask.evidence().getId(), "PRU-7"));
    }

    @Test
    void removingAndTyingASubtaskEvidenceIsRecordedOnTheSubtask() {
        subtask();
        UUID id = uploadedToSubtask(memberId, null).evidence().getId();

        new LinkEvidenceService(evidences, storyRepository, evidenceRepository, authors, activity, evidenceSubtasks)
                .execute(new LinkEvidenceCommand(memberId, workspace.getId(), id, criterion.id()));
        new DeleteEvidenceService(evidences, evidenceRepository, storage, activity, evidenceSubtasks)
                .execute(new DeleteEvidenceCommand(memberId, workspace.getId(), id));

        assertThat(history()).extracting(Activity::type, Activity::subtaskKey).containsExactly(
                tuple(ActivityType.EVIDENCE_ADDED, "PRU-7"),
                tuple(ActivityType.EVIDENCE_LINKED, "PRU-7"),
                tuple(ActivityType.EVIDENCE_REMOVED, "PRU-7"));
    }

    @Test
    void anUnknownSubtaskAndAStrangerGetNotFound() {
        subtask();

        assertThatThrownBy(() -> upload().execute(new UploadEvidenceCommand(memberId, workspace.getId(), null, "PRU-99", null, new ByteArrayInputStream(png(20)))))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> uploadedToSubtask(strangerId, null)).isInstanceOf(ResourceNotFoundException.class);
        assertThat(evidenceRepository.count()).isZero();
    }

    @Test
    void anUploadStoresTheFileUnderAServerKeyWithItsHashSizeAuthorAndHistory() throws Exception {
        byte[] content = png(40);

        EvidenceView view = upload().execute(new UploadEvidenceCommand(memberId, workspace.getId(), "pru-1", null, null, new ByteArrayInputStream(content)));

        Evidence evidence = view.evidence();
        assertThat(evidence.getStorageKey()).matches("2026/11/[0-9a-f-]{36}\\.png");
        assertThat(storage.bytes(evidence.getStorageKey())).isEqualTo(content);
        assertThat(evidence.getContentType()).isEqualTo("image/png");
        assertThat(evidence.getSize()).isEqualTo(40);
        assertThat(evidence.getSha256()).isEqualTo(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content)));
        assertThat(evidence.getStoryId()).isEqualTo(story.getId());
        assertThat(view.authorName()).isEqualTo("Ada");
        assertThat(evidence.isOptimized()).isTrue();
        assertThat(evidenceRepository.findById(evidence.getId())).isPresent();
        assertThat(history()).singleElement().satisfies(entry -> {
            assertThat(entry.type()).isEqualTo(ActivityType.EVIDENCE_ADDED);
            assertThat(entry.actorId()).isEqualTo(memberId);
            assertThat(entry.toValue()).isNull();
        });
    }

    @Test
    void aSmallerConversionIsWhatGetsStoredWithItsOwnTypeSizeAndHash() throws Exception {
        byte[] webp = "RIFF....WEBPVP8L".getBytes(StandardCharsets.US_ASCII);
        optimizer = (content, contentType) -> Optional.of(new OptimizedImage(webp, "image/webp"));

        Evidence evidence = uploaded(memberId, null).evidence();

        assertThat(evidence.getStorageKey()).endsWith(".webp");
        assertThat(evidence.getContentType()).isEqualTo("image/webp");
        assertThat(evidence.getSize()).isEqualTo(webp.length);
        assertThat(evidence.getSha256()).isEqualTo(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(webp)));
        assertThat(storage.bytes(evidence.getStorageKey())).isEqualTo(webp);
    }

    @Test
    void theOriginalIsKeptWhenTheConversionIsNotSmallerOrNotAnAcceptedType() {
        byte[] original = png(20);
        optimizer = (content, contentType) -> Optional.of(new OptimizedImage(new byte[content.length], "image/webp"));
        Evidence notSmaller = uploaded(memberId, null).evidence();
        optimizer = (content, contentType) -> Optional.of(new OptimizedImage(new byte[1], "image/gif"));
        Evidence otherType = uploaded(memberId, null).evidence();

        for (Evidence evidence : List.of(notSmaller, otherType)) {
            assertThat(evidence.getContentType()).isEqualTo("image/png");
            assertThat(evidence.getStorageKey()).endsWith(".png");
            assertThat(storage.bytes(evidence.getStorageKey())).isEqualTo(original);
        }
    }

    @Test
    void theConverterGetsTheWholeFileAndItsDetectedType() {
        byte[] content = png(40);
        List<String> seen = new ArrayList<>();
        optimizer = (bytes, contentType) -> {
            seen.add(contentType + ":" + bytes.length + ":" + Arrays.equals(bytes, content));
            return Optional.empty();
        };

        upload().execute(new UploadEvidenceCommand(memberId, workspace.getId(), "PRU-1", null, null, new ByteArrayInputStream(content)));

        assertThat(seen).containsExactly("image/png:40:true");
    }

    @Test
    void contentThatIsNotAnAcceptedImageIsRefusedWhateverTheClientClaims() {
        for (byte[] content : List.of("plain text".getBytes(StandardCharsets.UTF_8), "GIF89a...".getBytes(StandardCharsets.US_ASCII), new byte[0])) {
            assertThatThrownBy(() -> upload().execute(new UploadEvidenceCommand(memberId, workspace.getId(), "PRU-1", null, null, new ByteArrayInputStream(content))))
                    .isInstanceOfSatisfying(EvidenceRejectedException.class, rejected -> assertThat(rejected.getReason()).isEqualTo(EvidenceRejection.UNSUPPORTED_TYPE));
        }

        assertThat(storage.keys()).isEmpty();
        assertThat(evidenceRepository.all()).isEmpty();
    }

    @Test
    void aFileOverTheLimitIsRefusedAndLeavesNothingBehind() {
        assertThatThrownBy(() -> upload().execute(new UploadEvidenceCommand(memberId, workspace.getId(), "PRU-1", null, null, new ByteArrayInputStream(png((int) MAX_SIZE + 1)))))
                .isInstanceOfSatisfying(EvidenceRejectedException.class, rejected -> assertThat(rejected.getReason()).isEqualTo(EvidenceRejection.TOO_LARGE));

        assertThat(storage.keys()).isEmpty();
        assertThat(evidenceRepository.all()).isEmpty();
        assertThat(uploaded(memberId, null).evidence().getSize()).isEqualTo(20);
    }

    @Test
    void aFileOfExactlyTheLimitIsAccepted() {
        EvidenceView view = upload().execute(new UploadEvidenceCommand(memberId, workspace.getId(), "PRU-1", null, null, new ByteArrayInputStream(png((int) MAX_SIZE))));

        assertThat(view.evidence().getSize()).isEqualTo(MAX_SIZE);
    }

    @Test
    void aStrangerCannotUploadAndTheStreamIsStillClosed() {
        AtomicBoolean closed = new AtomicBoolean(false);
        InputStream content = new ByteArrayInputStream(png(20)) {
            @Override
            public void close() {
                closed.set(true);
            }
        };

        assertThatThrownBy(() -> upload().execute(new UploadEvidenceCommand(strangerId, workspace.getId(), "PRU-1", null, null, content)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(closed).isTrue();
        assertThat(storage.keys()).isEmpty();
    }

    @Test
    void whenTheRecordCannotBeSavedTheStoredFileIsRemoved() {
        evidenceRepository.failOnSave = true;

        assertThatThrownBy(() -> uploaded(memberId, null)).isInstanceOf(IllegalStateException.class);

        assertThat(storage.keys()).isEmpty();
    }

    @Test
    void anUploadCanBeTiedToACriterionOfItsStoryOnly() {
        EvidenceView tied = uploaded(memberId, criterion.id());

        assertThat(tied.evidence().getCriterionId()).isEqualTo(criterion.id());
        assertThat(history()).singleElement().satisfies(entry -> assertThat(entry.toValue()).isEqualTo(criterion.text()));
        assertThatThrownBy(() -> uploaded(memberId, otherStory.getAcceptanceCriteria().get(0).id()))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Acceptance criterion not found");
        assertThat(storage.keys()).hasSize(1);
    }

    @Test
    void membersListAndGetTheEvidencesOldestFirstAndStrangersSeeNothing() {
        EvidenceView first = uploaded(memberId, null);
        EvidenceView second = uploaded(ownerId, null);

        List<EvidenceView> listed = new ListEvidencesService(stories, subtasks, evidenceRepository, authors)
                .execute(new ListEvidencesQuery(ownerId, workspace.getId(), "PRU-1", null));
        assertThat(listed).extracting(view -> view.evidence().getId()).containsExactly(first.evidence().getId(), second.evidence().getId());
        assertThat(new GetEvidenceService(evidences, authors).execute(new GetEvidenceQuery(ownerId, workspace.getId(), first.evidence().getId())).authorName())
                .isEqualTo("Ada");

        assertThatThrownBy(() -> new ListEvidencesService(stories, subtasks, evidenceRepository, authors).execute(new ListEvidencesQuery(strangerId, workspace.getId(), "PRU-1", null)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> new GetEvidenceService(evidences, authors).execute(new GetEvidenceQuery(memberId, UUID.randomUUID(), first.evidence().getId())))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void theContentIsStreamedWhenTheStorageHasNoSignedUrls() throws Exception {
        Evidence evidence = uploaded(memberId, null).evidence();

        EvidenceContent content = new GetEvidenceContentService(evidences, storage, Duration.ofMinutes(5))
                .execute(new GetEvidenceContentQuery(ownerId, workspace.getId(), evidence.getId()));

        assertThat(content.signedUrl()).isNull();
        assertThat(content.file().size()).isEqualTo(20);
        assertThat(content.file().content().readAllBytes()).isEqualTo(png(20));
        assertThatThrownBy(() -> new GetEvidenceContentService(evidences, storage, Duration.ofMinutes(5))
                .execute(new GetEvidenceContentQuery(strangerId, workspace.getId(), evidence.getId())))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void aStorageWithSignedUrlsGetsARedirectInsteadOfAStream() {
        storage = InMemoryEvidenceStorage.signingUrlsUnder(URI.create("https://bucket.example.com/"));
        Evidence evidence = uploaded(memberId, null).evidence();

        EvidenceContent content = new GetEvidenceContentService(evidences, storage, Duration.ofMinutes(5))
                .execute(new GetEvidenceContentQuery(memberId, workspace.getId(), evidence.getId()));

        assertThat(content.file()).isNull();
        assertThat(content.signedUrl()).hasToString("https://bucket.example.com/" + evidence.getStorageKey() + "?expires=300");
    }

    @Test
    void eachViewerSeesWhichEvidencesTheyCanRemove() {
        uploaded(memberId, null);
        uploaded(otherMemberId, null);
        ListEvidencesService list = new ListEvidencesService(stories, subtasks, evidenceRepository, authors);

        assertThat(list.execute(new ListEvidencesQuery(memberId, workspace.getId(), "PRU-1", null))).extracting(EvidenceView::removable).containsExactly(true, false);
        assertThat(list.execute(new ListEvidencesQuery(adminId, workspace.getId(), "PRU-1", null))).extracting(EvidenceView::removable).containsExactly(true, true);
        assertThat(list.execute(new ListEvidencesQuery(ownerId, workspace.getId(), "PRU-1", null))).extracting(EvidenceView::removable).containsExactly(true, true);
    }

    @Test
    void ownersAndAdminsRemoveAnyEvidenceButOtherMembersOnlyTheirOwn() {
        DeleteEvidenceService delete = new DeleteEvidenceService(evidences, evidenceRepository, storage, activity, evidenceSubtasks);
        Evidence removedByAdmin = uploaded(memberId, null).evidence();
        Evidence removedByOwner = uploaded(memberId, null).evidence();

        assertThatThrownBy(() -> delete.execute(new DeleteEvidenceCommand(otherMemberId, workspace.getId(), removedByAdmin.getId())))
                .isInstanceOf(ForbiddenException.class);

        delete.execute(new DeleteEvidenceCommand(adminId, workspace.getId(), removedByAdmin.getId()));
        delete.execute(new DeleteEvidenceCommand(ownerId, workspace.getId(), removedByOwner.getId()));

        assertThat(storage.keys()).isEmpty();
        assertThat(evidenceRepository.all()).isEmpty();
        assertThat(history()).filteredOn(entry -> entry.type() == ActivityType.EVIDENCE_REMOVED)
                .extracting(Activity::actorId).containsExactly(adminId, ownerId);
    }

    @Test
    void theAuthorRemovesTheirEvidenceAndTheFileGoesWithTheRecord() {
        Evidence evidence = uploaded(memberId, null).evidence();
        DeleteEvidenceService delete = new DeleteEvidenceService(evidences, evidenceRepository, storage, activity, evidenceSubtasks);

        assertThatThrownBy(() -> delete.execute(new DeleteEvidenceCommand(strangerId, workspace.getId(), evidence.getId())))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(storage.keys()).containsExactly(evidence.getStorageKey());

        delete.execute(new DeleteEvidenceCommand(memberId, workspace.getId(), evidence.getId()));

        assertThat(storage.keys()).isEmpty();
        assertThat(evidenceRepository.all()).isEmpty();
        assertThat(history()).extracting(Activity::type).containsExactly(ActivityType.EVIDENCE_ADDED, ActivityType.EVIDENCE_REMOVED);
    }

    @Test
    void anyMemberTiesAnEvidenceToACriterionOfItsStoryAndTheHistoryKeepsTheTexts() {
        Evidence evidence = uploaded(memberId, null).evidence();
        LinkEvidenceService link = new LinkEvidenceService(evidences, storyRepository, evidenceRepository, authors, activity, evidenceSubtasks);

        assertThat(link.execute(new LinkEvidenceCommand(ownerId, workspace.getId(), evidence.getId(), criterion.id())).evidence().getCriterionId())
                .isEqualTo(criterion.id());
        link.execute(new LinkEvidenceCommand(ownerId, workspace.getId(), evidence.getId(), criterion.id()));
        link.execute(new LinkEvidenceCommand(ownerId, workspace.getId(), evidence.getId(), secondCriterion.id()));
        assertThat(link.execute(new LinkEvidenceCommand(ownerId, workspace.getId(), evidence.getId(), null)).evidence().getCriterionId()).isNull();

        assertThat(history()).extracting(Activity::type, Activity::fromValue, Activity::toValue).containsExactly(
                tuple(ActivityType.EVIDENCE_ADDED, null, null),
                tuple(ActivityType.EVIDENCE_LINKED, null, criterion.text()),
                tuple(ActivityType.EVIDENCE_LINKED, criterion.text(), secondCriterion.text()),
                tuple(ActivityType.EVIDENCE_UNLINKED, secondCriterion.text(), null));
    }

    @Test
    void aCriterionOfAnotherStoryOrAnUnknownOneCannotBeTied() {
        Evidence evidence = uploaded(memberId, null).evidence();
        LinkEvidenceService link = new LinkEvidenceService(evidences, storyRepository, evidenceRepository, authors, activity, evidenceSubtasks);

        for (UUID foreign : List.of(otherStory.getAcceptanceCriteria().get(0).id(), UUID.randomUUID())) {
            assertThatThrownBy(() -> link.execute(new LinkEvidenceCommand(memberId, workspace.getId(), evidence.getId(), foreign)))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        assertThat(evidenceRepository.findById(evidence.getId()).orElseThrow().getCriterionId()).isNull();
        assertThatThrownBy(() -> link.execute(new LinkEvidenceCommand(strangerId, workspace.getId(), evidence.getId(), criterion.id())))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void removingACriterionFromTheStoryUntiesItsEvidencesButKeepsThem() {
        when(storyRepository.save(any(UserStory.class))).thenAnswer(call -> call.getArgument(0));
        Evidence onFirst = uploaded(memberId, criterion.id()).evidence();
        Evidence onSecond = uploaded(memberId, secondCriterion.id()).evidence();

        new UpdateStoryService(stories, storyRepository, activity, evidenceRepository, TestEvents.silent()).execute(new UpdateStoryCommand(
                memberId, workspace.getId(), "PRU-1", "Login", null, StoryPriority.MEDIUM, null, List.of(),
                List.of(new ChecklistInput(secondCriterion.id(), "Remembers the email address", true)), null));

        assertThat(evidenceRepository.findById(onFirst.getId()).orElseThrow().getCriterionId()).isNull();
        assertThat(evidenceRepository.findById(onSecond.getId()).orElseThrow().getCriterionId()).isEqualTo(secondCriterion.id());
        assertThat(storage.keys()).hasSize(2);
    }

    @Test
    void anAdminDeletesTheStoryAndTheFilesOfItsEvidences() {
        uploaded(memberId, null);
        uploaded(ownerId, criterion.id());

        new DeleteStoryService(stories, storyRepository, evidenceRepository, storage, TestEvents.silent()).execute(new DeleteStoryCommand(adminId, workspace.getId(), "PRU-1"));

        verify(storyRepository).deleteById(story.getId());
        assertThat(storage.keys()).isEmpty();
    }

    @Test
    void aMemberEditsTheStoryButCannotDeleteItNorItsEvidenceFiles() {
        uploaded(memberId, null);
        DeleteStoryService delete = new DeleteStoryService(stories, storyRepository, evidenceRepository, storage, TestEvents.silent());

        assertThatThrownBy(() -> delete.execute(new DeleteStoryCommand(memberId, workspace.getId(), "PRU-1")))
                .isInstanceOfSatisfying(PermissionDeniedException.class,
                        denied -> assertThat(denied.getPermission()).isEqualTo("DELETE_STORIES"));

        verify(storyRepository, never()).deleteById(any());
        assertThat(storage.keys()).hasSize(1);
    }

    /** A plain map, standing in for the database; the database itself is covered by EvidenceIT. */
    static final class InMemoryEvidenceRepository implements EvidenceRepositoryPort {

        private final Map<UUID, Evidence> rows = new LinkedHashMap<>();
        boolean failOnSave;
        int lookups;

        @Override
        public Evidence save(Evidence evidence) {
            if (failOnSave) {
                throw new IllegalStateException("database is down");
            }

            rows.put(evidence.getId(), evidence);
            return evidence;
        }

        @Override
        public Optional<Evidence> findById(UUID id) {
            return Optional.ofNullable(rows.get(id));
        }

        @Override
        public void delete(Evidence evidence) {
            rows.remove(evidence.getId());
        }

        @Override
        public List<Evidence> findOfSubtask(UUID subtaskId) {
            return rows.values().stream().filter(evidence -> subtaskId.equals(evidence.getSubtaskId())).toList();
        }

        @Override
        public List<Evidence> findOfStory(UUID storyId) {
            return rows.values().stream().filter(evidence -> evidence.getStoryId().equals(storyId)).toList();
        }

        @Override
        public void unlinkCriteriaNotIn(UUID storyId, Collection<UUID> criterionIds) {
            findOfStory(storyId).stream()
                    .filter(evidence -> evidence.getCriterionId() != null && !criterionIds.contains(evidence.getCriterionId()))
                    .forEach(evidence -> evidence.linkTo(null));
        }

        @Override
        public List<String> findKeysOfWorkspace(UUID workspaceId) {
            return rows.values().stream().filter(evidence -> evidence.getWorkspaceId().equals(workspaceId)).map(Evidence::getStorageKey).toList();
        }

        @Override
        public Set<String> findExistingKeys(Collection<String> keys) {
            lookups++;
            return rows.values().stream().map(Evidence::getStorageKey).filter(keys::contains).collect(Collectors.toSet());
        }

        @Override
        public long count() {
            return rows.size();
        }

        @Override
        public List<Evidence> findNotOptimized(UUID after, int limit) {
            return rows.values().stream()
                    .filter(evidence -> !evidence.isOptimized() && (after == null || evidence.getId().compareTo(after) > 0))
                    .sorted(Comparator.comparing(Evidence::getId))
                    .limit(limit)
                    .toList();
        }

        @Override
        public boolean replaceFile(UUID id, String currentKey, String newKey, String contentType, long size, String sha256) {
            Evidence current = rows.get(id);

            if (current == null || !current.getStorageKey().equals(currentKey)) {
                return false;
            }

            rows.put(id, Evidence.restore(id, current.getWorkspaceId(), current.getStoryId(), current.getSubtaskId(), current.getCriterionId(), newKey, contentType,
                    size, sha256, current.getAuthorId(), current.getCreatedAt(), true));
            return true;
        }

        @Override
        public void markOptimized(UUID id) {
            Evidence current = rows.get(id);
            rows.put(id, Evidence.restore(id, current.getWorkspaceId(), current.getStoryId(), current.getSubtaskId(), current.getCriterionId(), current.getStorageKey(),
                    current.getContentType(), current.getSize(), current.getSha256(), current.getAuthorId(), current.getCreatedAt(), true));
        }

        List<Evidence> all() {
            return new ArrayList<>(rows.values());
        }
    }
}
