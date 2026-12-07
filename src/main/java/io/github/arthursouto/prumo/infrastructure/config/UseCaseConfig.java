package io.github.arthursouto.prumo.infrastructure.config;

import io.github.arthursouto.prumo.application.port.in.*;
import io.github.arthursouto.prumo.application.port.out.*;
import io.github.arthursouto.prumo.application.usecase.*;
import io.github.arthursouto.prumo.infrastructure.adapter.out.security.SecurePersonalAccessTokenCodec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

import java.time.Clock;

@Configuration
public class UseCaseConfig {

    static final DataSize AVATAR_MAX_SIZE = DataSize.ofMegabytes(2);

    @Bean
    RegisterUserUseCase registerUserUseCase(UserRepositoryPort userRepository, PasswordHasherPort passwordHasher) {
        return new RegisterUserService(userRepository, passwordHasher);
    }

    @Bean
    AuthenticateUserUseCase authenticateUserUseCase(UserRepositoryPort userRepository,
                                                    PasswordHasherPort passwordHasher) {
        return new AuthenticateUserService(userRepository, passwordHasher);
    }

    @Bean
    StartOAuthLoginUseCase startOAuthLoginUseCase(UserRepositoryPort userRepository,
                                                  UserIdentityRepositoryPort identityRepository,
                                                  AuthorizationCodeRepositoryPort codeRepository,
                                                  AuthorizationCodeCodecPort codeCodec,
                                                  Clock clock,
                                                  OAuthProperties properties) {
        return new StartOAuthLoginService(
                userRepository,
                identityRepository,
                codeRepository, codeCodec, clock, properties.codeTtl());
    }

    @Bean
    ExchangeOAuthCodeUseCase exchangeOAuthCodeUseCase(UserRepositoryPort userRepository,
                                                      AuthorizationCodeRepositoryPort codeRepository,
                                                      AuthorizationCodeCodecPort codeCodec,
                                                      Clock clock,
                                                      IssueTokensUseCase issueTokens) {
        return new ExchangeOAuthCodeService(userRepository, codeRepository, codeCodec, clock, issueTokens);
    }

    @Bean
    CreateLinkTokenUseCase createLinkTokenUseCase(UserRepositoryPort userRepository,
                                                  AuthorizationCodeRepositoryPort codeRepository,
                                                  AuthorizationCodeCodecPort codeCodec,
                                                  Clock clock,
                                                  OAuthProperties properties) {
        return new CreateLinkTokenService(userRepository, codeRepository, codeCodec, clock, properties.codeTtl());
    }

    @Bean
    LinkOAuthIdentityUseCase linkOAuthIdentityUseCase(UserRepositoryPort userRepository,
                                                      UserIdentityRepositoryPort identityRepository,
                                                      AuthorizationCodeRepositoryPort codeRepository,
                                                      AuthorizationCodeCodecPort codeCodec,
                                                      Clock clock) {
        return new LinkOAuthIdentityService(userRepository, identityRepository, codeRepository, codeCodec, clock);
    }

    @Bean
    UnlinkOAuthIdentityUseCase unlinkOAuthIdentityUseCase(UserRepositoryPort userRepository,
                                                          UserIdentityRepositoryPort identityRepository) {
        return new UnlinkOAuthIdentityService(userRepository, identityRepository);
    }

    @Bean
    GetUserIdentitiesUseCase getUserIdentitiesUseCase(UserIdentityRepositoryPort identityRepository) {
        return new GetUserIdentitiesService(identityRepository);
    }

    @Bean
    GetCurrentUserUseCase getCurrentUserUseCase(UserRepositoryPort userRepository) {
        return new GetCurrentUserService(userRepository);
    }

    @Bean
    UpdateProfileUseCase updateProfileUseCase(UserRepositoryPort userRepository) {
        return new UpdateProfileService(userRepository);
    }

    @Bean
    ChangePasswordUseCase changePasswordUseCase(UserRepositoryPort userRepository,
                                                PasswordHasherPort passwordHasher,
                                                RefreshTokenRepositoryPort refreshTokenRepository,
                                                Clock clock) {
        return new ChangePasswordService(userRepository, passwordHasher, refreshTokenRepository, clock);
    }

    @Bean
    ChangeAvatarUseCase changeAvatarUseCase(UserRepositoryPort userRepository, AvatarImages avatarImages) {
        return new ChangeAvatarService(userRepository, avatarImages);
    }

    @Bean
    RemoveAvatarUseCase removeAvatarUseCase(UserRepositoryPort userRepository, AvatarImages avatarImages) {
        return new RemoveAvatarService(userRepository, avatarImages);
    }

    @Bean
    IssueTokensUseCase issueTokensUseCase(UserRepositoryPort userRepository,
                                          RefreshTokenRepositoryPort refreshTokenRepository,
                                          AccessTokenIssuerPort accessTokenIssuer,
                                          RefreshTokenCodecPort refreshTokenCodec,
                                          Clock clock,
                                          JwtProperties properties) {
        return new IssueTokensService(
                userRepository,
                refreshTokenRepository,
                accessTokenIssuer,
                refreshTokenCodec,
                clock,
                properties.refreshTokenTtl()
        );
    }

    @Bean
    RefreshTokensUseCase refreshTokensUseCase(UserRepositoryPort userRepository,
                                              RefreshTokenRepositoryPort refreshTokenRepository,
                                              AccessTokenIssuerPort accessTokenIssuer,
                                              RefreshTokenCodecPort refreshTokenCodec,
                                              Clock clock,
                                              JwtProperties properties) {
        return new RefreshTokensService(
                userRepository,
                refreshTokenRepository,
                accessTokenIssuer,
                refreshTokenCodec,
                clock,
                properties.refreshTokenTtl()
        );
    }

    @Bean
    RevokeRefreshTokenUseCase revokeRefreshTokenUseCase(RefreshTokenRepositoryPort refreshTokenRepository,
                                                        RefreshTokenCodecPort refreshTokenCodec,
                                                        Clock clock) {
        return new RevokeRefreshTokenService(refreshTokenRepository, refreshTokenCodec, clock);
    }

    @Bean
    CreateWorkspaceUseCase createWorkspaceUseCase(WorkspaceAccess access, WorkspaceRepositoryPort workspaceRepository) {
        return new CreateWorkspaceService(access, workspaceRepository);
    }

    @Bean
    ListWorkspacesUseCase listWorkspacesUseCase(WorkspaceRepositoryPort workspaceRepository) {
        return new ListWorkspacesService(workspaceRepository);
    }

    @Bean
    ListWorkspaceOverviewsUseCase listWorkspaceOverviewsUseCase(WorkspaceRepositoryPort workspaceRepository,
                                                                BoardRepositoryPort boardRepository,
                                                                StoryRepositoryPort storyRepository,
                                                                UserRepositoryPort userRepository) {
        return new ListWorkspaceOverviewsService(workspaceRepository, boardRepository, storyRepository, userRepository);
    }

    @Bean
    GetWorkspaceUseCase getWorkspaceUseCase(WorkspaceRepositoryPort workspaceRepository) {
        return new GetWorkspaceService(workspaceRepository);
    }

    @Bean
    UpdateWorkspaceUseCase updateWorkspaceUseCase(WorkspaceAccess access, WorkspaceRepositoryPort workspaceRepository) {
        return new UpdateWorkspaceService(access, workspaceRepository);
    }

    @Bean
    DeleteWorkspaceUseCase deleteWorkspaceUseCase(WorkspaceAccess access,
                                                  WorkspaceRepositoryPort workspaceRepository,
                                                  EvidenceRepositoryPort evidenceRepository,
                                                  EvidenceStoragePort storage,
                                                  AvatarImages avatarImages) {
        return new DeleteWorkspaceService(access, workspaceRepository, evidenceRepository, storage, avatarImages);
    }

    @Bean
    AvatarImages avatarImages(AvatarRepositoryPort avatarRepository, MediaTypeDetectorPort detector, ImageOptimizerPort optimizer, Clock clock) {
        return new AvatarImages(avatarRepository, detector, optimizer, clock, AVATAR_MAX_SIZE.toBytes());
    }

    @Bean
    GetAvatarUseCase getAvatarUseCase(AvatarRepositoryPort avatarRepository) {
        return new GetAvatarService(avatarRepository);
    }

    @Bean
    ChangeWorkspaceAvatarUseCase changeWorkspaceAvatarUseCase(WorkspaceAccess access, WorkspaceRepositoryPort workspaceRepository, AvatarImages avatarImages) {
        return new ChangeWorkspaceAvatarService(access, workspaceRepository, avatarImages);
    }

    @Bean
    RemoveWorkspaceAvatarUseCase removeWorkspaceAvatarUseCase(WorkspaceAccess access, WorkspaceRepositoryPort workspaceRepository, AvatarImages avatarImages) {
        return new RemoveWorkspaceAvatarService(access, workspaceRepository, avatarImages);
    }

    @Bean
    WorkspaceAccess workspaceAccess(WorkspaceRepositoryPort workspaceRepository, CallerScopePort callerScope) {
        return new WorkspaceAccess(workspaceRepository, callerScope);
    }

    @Bean
    InviteViews inviteViews(UserRepositoryPort userRepository) {
        return new InviteViews(userRepository);
    }

    @Bean
    InviteAccess inviteAccess(WorkspaceAccess access, WorkspaceInviteRepositoryPort inviteRepository) {
        return new InviteAccess(access, inviteRepository);
    }

    @Bean
    InviteTokens inviteTokens(WorkspaceInviteRepositoryPort inviteRepository, InviteTokenCodecPort tokenCodec) {
        return new InviteTokens(inviteRepository, tokenCodec);
    }

    @Bean
    CreateInviteUseCase createInviteUseCase(WorkspaceAccess access,
                                            WorkspaceInviteRepositoryPort inviteRepository,
                                            UserRepositoryPort userRepository,
                                            InviteTokenCodecPort tokenCodec,
                                            InviteViews views,
                                            Clock clock,
                                            InviteProperties properties) {
        return new CreateInviteService(access, inviteRepository, userRepository, tokenCodec, views, clock, properties.ttl());
    }

    @Bean
    ListInvitesUseCase listInvitesUseCase(WorkspaceAccess access,
                                          WorkspaceInviteRepositoryPort inviteRepository,
                                          InviteViews views,
                                          Clock clock) {
        return new ListInvitesService(access, inviteRepository, views, clock);
    }

    @Bean
    ReissueInviteUseCase reissueInviteUseCase(InviteAccess invites,
                                              WorkspaceInviteRepositoryPort inviteRepository,
                                              InviteTokenCodecPort tokenCodec,
                                              InviteViews views,
                                              Clock clock,
                                              InviteProperties properties) {
        return new ReissueInviteService(invites, inviteRepository, tokenCodec, views, clock, properties.ttl());
    }

    @Bean
    RevokeInviteUseCase revokeInviteUseCase(InviteAccess invites, WorkspaceInviteRepositoryPort inviteRepository, Clock clock) {
        return new RevokeInviteService(invites, inviteRepository, clock);
    }

    @Bean
    GetInviteByTokenUseCase getInviteByTokenUseCase(InviteTokens tokens,
                                                    WorkspaceRepositoryPort workspaceRepository,
                                                    InviteViews views,
                                                    Clock clock) {
        return new GetInviteByTokenService(tokens, workspaceRepository, views, clock);
    }

    @Bean
    AcceptInviteUseCase acceptInviteUseCase(InviteTokens tokens,
                                            WorkspaceInviteRepositoryPort inviteRepository,
                                            WorkspaceRepositoryPort workspaceRepository,
                                            UserRepositoryPort userRepository,
                                            Clock clock) {
        return new AcceptInviteService(tokens, inviteRepository, workspaceRepository, userRepository, clock);
    }

    @Bean
    BoardProvisioner boardProvisioner(BoardRepositoryPort boardRepository) {
        return new BoardProvisioner(boardRepository);
    }

    @Bean
    StoryLookup storyLookup(WorkspaceAccess access, StoryRepositoryPort storyRepository) {
        return new StoryLookup(access, storyRepository);
    }

    @Bean
    GithubTokens githubTokens(
            GithubConnectionRepositoryPort connectionRepository,
            TokenCipherPort cipher
    ) {
        return new GithubTokens(connectionRepository, cipher);
    }

    @Bean
    RepositoryConnector repositoryConnector(ConnectedRepositoryPort repositoryPort) {
        return new RepositoryConnector(repositoryPort);
    }

    @Bean
    PullRequestSyncer pullRequestSyncer(
            GithubConnectionRepositoryPort connectionRepository,
            TokenCipherPort cipher,
            GithubPort github,
            StoryRepositoryPort storyRepository,
            SubtaskRepositoryPort subtaskRepository,
            SubtaskWorkflow workflow,
            BoardRepositoryPort boardRepository,
            ConnectedRepositoryPort repositoryPort,
            WorkspaceRepositoryPort workspaceRepository,
            Clock clock,
            WorkspaceEvents workspaceEvents
    ) {
        return new PullRequestSyncer(
                connectionRepository,
                cipher,
                github,
                storyRepository,
                subtaskRepository,
                workflow,
                boardRepository,
                repositoryPort,
                workspaceRepository,
                clock,
                workspaceEvents
        );
    }

    @Bean
    GetBoardUseCase getBoardUseCase(
            WorkspaceAccess access,
            BoardProvisioner boards,
            StoryRepositoryPort storyRepository,
            SubtaskRepositoryPort subtaskRepository
    , WorkspaceEventPort workspaceEvents) {
        return new GetBoardService(access, boards, storyRepository, subtaskRepository, workspaceEvents);
    }

    @Bean
    UpdateBoardSettingsUseCase updateBoardSettingsUseCase(
            WorkspaceAccess access,
            BoardProvisioner boards,
            BoardRepositoryPort boardRepository,
            StoryRepositoryPort storyRepository,
            WorkspaceEvents workspaceEvents
    ) {
        return new UpdateBoardSettingsService(access, boards, boardRepository, storyRepository, workspaceEvents);
    }

    @Bean
    CreateColumnUseCase createColumnUseCase(
            WorkspaceAccess access,
            BoardProvisioner boards,
            BoardRepositoryPort boardRepository,
            WorkspaceEvents workspaceEvents
    ) {
        return new CreateColumnService(access, boards, boardRepository, workspaceEvents);
    }

    @Bean
    RenameColumnUseCase renameColumnUseCase(
            WorkspaceAccess access,
            BoardProvisioner boards,
            BoardRepositoryPort boardRepository,
            WorkspaceEvents workspaceEvents
    ) {
        return new RenameColumnService(access, boards, boardRepository, workspaceEvents);
    }

    @Bean
    ReorderColumnsUseCase reorderColumnsUseCase(
            WorkspaceAccess access,
            BoardProvisioner boards,
            BoardRepositoryPort boardRepository,
            WorkspaceEvents workspaceEvents
    ) {
        return new ReorderColumnsService(access, boards, boardRepository, workspaceEvents);
    }

    @Bean
    DeleteColumnUseCase deleteColumnUseCase(
            WorkspaceAccess access,
            BoardProvisioner boards,
            BoardRepositoryPort boardRepository,
            StoryRepositoryPort storyRepository,
            WorkspaceEvents workspaceEvents
    ) {
        return new DeleteColumnService(access, boards, boardRepository, storyRepository, workspaceEvents);
    }

    @Bean
    CreateStoryUseCase createStoryUseCase(
            WorkspaceAccess access,
            BoardProvisioner boards,
            BoardRepositoryPort boardRepository,
            StoryRepositoryPort storyRepository,
            ActivityLog activity,
            WorkspaceEvents workspaceEvents
    ) {
        return new CreateStoryService(access, boards, boardRepository, storyRepository, activity, workspaceEvents);
    }

    @Bean
    ListStoriesUseCase listStoriesUseCase(
            WorkspaceAccess access,
            StoryRepositoryPort storyRepository
    ) {
        return new ListStoriesService(access, storyRepository);
    }

    @Bean
    GetStoryUseCase getStoryUseCase(WorkspaceAccess access, StoryRepositoryPort storyRepository) {
        return new GetStoryService(access, storyRepository);
    }

    @Bean
    RenameStoryUseCase renameStoryUseCase(StoryLookup stories, UpdateStoryUseCase updateStory) {
        return new RenameStoryService(stories, updateStory);
    }

    @Bean
    UpdateStoryUseCase updateStoryUseCase(StoryLookup stories, StoryRepositoryPort storyRepository, ActivityLog activity, EvidenceRepositoryPort evidenceRepository, WorkspaceEvents workspaceEvents) {
        return new UpdateStoryService(stories, storyRepository, activity, evidenceRepository, workspaceEvents);
    }

    @Bean
    DeleteStoryUseCase deleteStoryUseCase(StoryLookup stories,
                                          StoryRepositoryPort storyRepository,
                                          EvidenceRepositoryPort evidenceRepository,
                                          EvidenceStoragePort storage,
                                          WorkspaceEvents workspaceEvents) {
        return new DeleteStoryService(stories, storyRepository, evidenceRepository, storage, workspaceEvents);
    }

    @Bean
    SetChecklistItemDoneUseCase setChecklistItemDoneUseCase(
            StoryLookup stories,
            StoryRepositoryPort storyRepository,
            WorkspaceEvents workspaceEvents
    ) {
        return new SetChecklistItemDoneService(stories, storyRepository, workspaceEvents);
    }

    @Bean
    MoveStoryUseCase moveStoryUseCase(
            WorkspaceAccess access,
            BoardProvisioner boards,
            StoryLookup stories,
            StoryRepositoryPort storyRepository,
            ActivityLog activity,
            WorkspaceEvents workspaceEvents
    ) {
        return new MoveStoryService(access, boards, stories, storyRepository, activity, workspaceEvents);
    }

    @Bean
    SaveGithubTokenUseCase saveGithubTokenUseCase(
            GithubPort github,
            GithubConnectionRepositoryPort connectionRepository,
            TokenCipherPort cipher,
            Clock clock
    ) {
        return new SaveGithubTokenService(github, connectionRepository, cipher, clock);
    }

    @Bean
    GetGithubConnectionUseCase getGithubConnectionUseCase(
            GithubConnectionRepositoryPort connectionRepository
    ) {
        return new GetGithubConnectionService(connectionRepository);
    }

    @Bean
    RemoveGithubTokenUseCase removeGithubTokenUseCase(
            GithubConnectionRepositoryPort connectionRepository
    ) {
        return new RemoveGithubTokenService(connectionRepository);
    }

    @Bean
    ListAccessibleRepositoriesUseCase listAccessibleRepositoriesUseCase(
            GithubTokens tokens,
            GithubPort github
    ) {
        return new ListAccessibleRepositoriesService(tokens, github);
    }

    @Bean
    ConnectRepositoryUseCase connectRepositoryUseCase(
            WorkspaceAccess access,
            GithubTokens tokens,
            GithubPort github,
            RepositoryConnector connector
    ) {
        return new ConnectRepositoryService(access, tokens, github, connector);
    }

    @Bean
    ListConnectedRepositoriesUseCase listConnectedRepositoriesUseCase(
            WorkspaceAccess access,
            ConnectedRepositoryPort repositoryPort
    ) {
        return new ListConnectedRepositoriesService(access, repositoryPort);
    }

    @Bean
    DisconnectRepositoryUseCase disconnectRepositoryUseCase(
            WorkspaceAccess access,
            ConnectedRepositoryPort repositoryPort
    ) {
        return new DisconnectRepositoryService(access, repositoryPort);
    }

    @Bean
    TakeOverRepositoryUseCase takeOverRepositoryUseCase(
            WorkspaceAccess access,
            GithubTokens tokens,
            GithubPort github,
            ConnectedRepositoryPort repositoryPort
    ) {
        return new TakeOverRepositoryService(access, tokens, github, repositoryPort);
    }

    @Bean
    LinkStoryRepositoryUseCase linkStoryRepositoryUseCase(
            StoryLookup stories,
            StoryRepositoryPort storyRepository,
            ConnectedRepositoryPort repositoryPort,
            WorkspaceEvents workspaceEvents
    ) {
        return new LinkStoryRepositoryService(stories, storyRepository, repositoryPort, workspaceEvents);
    }



    @Bean
    CreateStoryRepositoryUseCase createStoryRepositoryUseCase(
            StoryLookup stories,
            StoryRepositoryPort storyRepository,
            GithubTokens tokens,
            GithubPort github,
            RepositoryConnector connector,
            WorkspaceEvents workspaceEvents
    ) {
        return new CreateStoryRepositoryService(stories, storyRepository, tokens, github, connector, workspaceEvents);
    }

    @Bean
    SyncWorkspacePullRequestsUseCase syncWorkspacePullRequestsUseCase(
            WorkspaceAccess access,
            ConnectedRepositoryPort repositoryPort,
            PullRequestSyncer syncer
    ) {
        return new SyncWorkspacePullRequestsService(access, repositoryPort, syncer);
    }

    @Bean
    SyncAllPullRequestsUseCase syncAllPullRequestsUseCase(
            ConnectedRepositoryPort repositoryPort,
            PullRequestSyncer syncer
    ) {
        return new SyncAllPullRequestsService(repositoryPort, syncer);
    }

    @Bean
    AssignStoryUseCase assignStoryUseCase(StoryLookup stories, WorkspaceAccess access, StoryRepositoryPort storyRepository, ActivityLog activity, WorkspaceEvents workspaceEvents) {
        return new AssignStoryService(stories, access, storyRepository, activity, workspaceEvents);
    }

    @Bean
    ListWorkspaceMembersUseCase listWorkspaceMembersUseCase(WorkspaceAccess access, UserRepositoryPort userRepository) {
        return new ListWorkspaceMembersService(access, userRepository);
    }

    @Bean
    RemoveWorkspaceMemberUseCase removeWorkspaceMemberUseCase(WorkspaceAccess access, WorkspaceRepositoryPort workspaceRepository,
                                                              Presences presences,
                                                              WorkspaceEvents workspaceEvents) {
        return new RemoveWorkspaceMemberService(access, workspaceRepository, presences, workspaceEvents);
    }

    @Bean
    ChangeMemberRoleUseCase changeMemberRoleUseCase(WorkspaceAccess access,
                                                    WorkspaceRepositoryPort workspaceRepository,
                                                    UserRepositoryPort userRepository) {
        return new ChangeMemberRoleService(access, workspaceRepository, userRepository);
    }

    @Bean
    LeaveWorkspaceUseCase leaveWorkspaceUseCase(WorkspaceAccess access, WorkspaceRepositoryPort workspaceRepository,
                                                              Presences presences,
                                                              WorkspaceEvents workspaceEvents) {
        return new LeaveWorkspaceService(access, workspaceRepository, presences, workspaceEvents);
    }

    @Bean
    SubtaskLookup subtaskLookup(WorkspaceAccess access, SubtaskRepositoryPort subtaskRepository, StoryRepositoryPort storyRepository) {
        return new SubtaskLookup(access, subtaskRepository, storyRepository);
    }

    @Bean
    ActivityLog activityLog(ActivityRepositoryPort activityRepository) {
        return new ActivityLog(activityRepository);
    }

    @Bean
    ListActivityUseCase listActivityUseCase(
            StoryLookup stories,
            SubtaskLookup lookup,
            ActivityRepositoryPort activityRepository,
            UserRepositoryPort userRepository
    ) {
        return new ListActivityService(stories, lookup, activityRepository, userRepository);
    }

    @Bean
    ListWorkspaceActivityUseCase listWorkspaceActivityUseCase(
            WorkspaceAccess access,
            WorkspaceActivityRepositoryPort workspaceActivityRepository,
            UserRepositoryPort userRepository
    ) {
        return new ListWorkspaceActivityService(access, workspaceActivityRepository, userRepository);
    }

    @Bean
    SubtaskWorkflow subtaskWorkflow(SubtaskRepositoryPort subtaskRepository, StoryRepositoryPort storyRepository, ActivityLog activity) {
        return new SubtaskWorkflow(subtaskRepository, storyRepository, activity);
    }

    @Bean
    WorkspaceEvents workspaceEvents(WorkspaceEventPort port, StoryRepositoryPort storyRepository, SubtaskRepositoryPort subtaskRepository) {
        return new WorkspaceEvents(port, storyRepository, subtaskRepository);
    }

    @Bean
    CreateSubtaskUseCase createSubtaskUseCase(
            StoryLookup stories,
            SubtaskLookup lookup,
            BoardProvisioner boards,
            BoardRepositoryPort boardRepository,
            SubtaskRepositoryPort subtaskRepository,
            ConnectedRepositoryPort repositoryPort,
            GithubTokens tokens,
            GithubPort github,
            ActivityLog activity,
            WorkspaceEvents workspaceEvents
    ) {
        return new CreateSubtaskService(stories, lookup, boards, boardRepository, subtaskRepository, repositoryPort, tokens, github, activity, workspaceEvents);
    }

    @Bean
    ListSubtasksUseCase listSubtasksUseCase(StoryLookup stories, SubtaskLookup lookup, SubtaskRepositoryPort subtaskRepository) {
        return new ListSubtasksService(stories, lookup, subtaskRepository);
    }

    @Bean
    GetSubtaskUseCase getSubtaskUseCase(SubtaskLookup lookup) {
        return new GetSubtaskService(lookup);
    }

    @Bean
    UpdateSubtaskUseCase updateSubtaskUseCase(SubtaskLookup lookup, SubtaskRepositoryPort subtaskRepository, WorkspaceEvents workspaceEvents) {
        return new UpdateSubtaskService(lookup, subtaskRepository, workspaceEvents);
    }

    @Bean
    ChangeSubtaskStatusUseCase changeSubtaskStatusUseCase(SubtaskLookup lookup, BoardProvisioner boards, SubtaskWorkflow workflow, WorkspaceEvents workspaceEvents) {
        return new ChangeSubtaskStatusService(lookup, boards, workflow, workspaceEvents);
    }

    @Bean
    DeleteSubtaskUseCase deleteSubtaskUseCase(SubtaskLookup lookup, SubtaskRepositoryPort subtaskRepository, WorkspaceEvents workspaceEvents) {
        return new DeleteSubtaskService(lookup, subtaskRepository, workspaceEvents);
    }

    @Bean
    SuggestSubtaskBranchUseCase suggestSubtaskBranchUseCase(SubtaskLookup lookup) {
        return new SuggestSubtaskBranchService(lookup);
    }

    @Bean
    CreateSubtaskBranchUseCase createSubtaskBranchUseCase(
            SubtaskLookup lookup,
            SubtaskRepositoryPort subtaskRepository,
            ConnectedRepositoryPort repositoryPort,
            GithubTokens tokens,
            GithubPort github,
            WorkspaceEvents workspaceEvents
    ) {
        return new CreateSubtaskBranchService(lookup, subtaskRepository, repositoryPort, tokens, github, workspaceEvents);
    }

    @Bean
    CommentAuthors commentAuthors(UserRepositoryPort userRepository) {
        return new CommentAuthors(userRepository);
    }

    @Bean
    CommentAccess commentAccess(WorkspaceAccess access, CommentRepositoryPort commentRepository) {
        return new CommentAccess(access, commentRepository);
    }

    @Bean
    ListCommentsUseCase listCommentsUseCase(StoryLookup stories, SubtaskLookup subtasks, CommentRepositoryPort commentRepository, CommentAuthors authors) {
        return new ListCommentsService(stories, subtasks, commentRepository, authors);
    }

    @Bean
    AddCommentUseCase addCommentUseCase(StoryLookup stories, SubtaskLookup subtasks, CommentRepositoryPort commentRepository, CommentAuthors authors, WorkspaceEvents workspaceEvents) {
        return new AddCommentService(stories, subtasks, commentRepository, authors, workspaceEvents);
    }

    @Bean
    EditCommentUseCase editCommentUseCase(CommentAccess comments, CommentRepositoryPort commentRepository, CommentAuthors authors, WorkspaceEvents workspaceEvents) {
        return new EditCommentService(comments, commentRepository, authors, workspaceEvents);
    }

    @Bean
    DeleteCommentUseCase deleteCommentUseCase(CommentAccess comments, CommentRepositoryPort commentRepository, WorkspaceEvents workspaceEvents) {
        return new DeleteCommentService(comments, commentRepository, workspaceEvents);
    }

    @Bean
    EvidenceAuthors evidenceAuthors(UserRepositoryPort userRepository, WorkspaceAccess access, EvidenceSubtasks subtasks) {
        return new EvidenceAuthors(userRepository, access, subtasks);
    }

    @Bean
    EvidenceSubtasks evidenceSubtasks(SubtaskRepositoryPort subtaskRepository) {
        return new EvidenceSubtasks(subtaskRepository);
    }

    @Bean
    EvidenceAccess evidenceAccess(WorkspaceAccess access, EvidenceRepositoryPort evidenceRepository) {
        return new EvidenceAccess(access, evidenceRepository);
    }

    @Bean
    ListEvidencesUseCase listEvidencesUseCase(StoryLookup stories, SubtaskLookup subtasks, EvidenceRepositoryPort evidenceRepository, EvidenceAuthors authors) {
        return new ListEvidencesService(stories, subtasks, evidenceRepository, authors);
    }

    @Bean
    GetEvidenceUseCase getEvidenceUseCase(EvidenceAccess evidences, EvidenceAuthors authors) {
        return new GetEvidenceService(evidences, authors);
    }

    @Bean
    DeleteEvidenceUseCase deleteEvidenceUseCase(EvidenceAccess evidences,
                                                EvidenceRepositoryPort evidenceRepository,
                                                EvidenceStoragePort storage,
                                                ActivityLog activity, EvidenceSubtasks subtasks) {
        return new DeleteEvidenceService(evidences, evidenceRepository, storage, activity, subtasks);
    }

    @Bean
    LinkEvidenceUseCase linkEvidenceUseCase(EvidenceAccess evidences,
                                            StoryRepositoryPort storyRepository,
                                            EvidenceRepositoryPort evidenceRepository,
                                            EvidenceAuthors authors,
                                            ActivityLog activity, EvidenceSubtasks subtasks) {
        return new LinkEvidenceService(evidences, storyRepository, evidenceRepository, authors, activity, subtasks);
    }

    @Bean
    CleanOrphanEvidenceFilesUseCase cleanOrphanEvidenceFilesUseCase(EvidenceRepositoryPort evidenceRepository,
                                                                    EvidenceStoragePort storage,
                                                                    Clock clock,
                                                                    StorageProperties properties) {
        return new CleanOrphanEvidenceFilesService(evidenceRepository, storage, clock, properties.cleanup().grace());
    }

    @Bean
    OptimizeStoredEvidencesUseCase optimizeStoredEvidencesUseCase(EvidenceRepositoryPort evidenceRepository,
                                                                  EvidenceStoragePort storage,
                                                                  ImageOptimizerPort optimizer,
                                                                  EvidenceKeys keys) {
        return new OptimizeStoredEvidencesService(evidenceRepository, storage, optimizer, keys);
    }

    @Bean
    EvidenceKeys evidenceKeys(Clock clock) {
        return new EvidenceKeys(clock);
    }

    @Bean
    UploadEvidenceUseCase uploadEvidenceUseCase(StoryLookup stories,
                                                SubtaskLookup subtasks,
                                                EvidenceRepositoryPort evidenceRepository,
                                                EvidenceStoragePort storage,
                                                MediaTypeDetectorPort detector,
                                                ImageOptimizerPort optimizer,
                                                EvidenceKeys keys,
                                                EvidenceAuthors authors,
                                                ActivityLog activity,
                                                StorageProperties properties) {
        return new UploadEvidenceService(stories, subtasks, evidenceRepository, storage, detector, optimizer, keys, authors, activity, properties.maxFileSize().toBytes());
    }

    @Bean
    GetEvidenceContentUseCase getEvidenceContentUseCase(EvidenceAccess evidences, EvidenceStoragePort storage, StorageProperties properties) {
        return new GetEvidenceContentService(evidences, storage, properties.signedUrlTtl());
    }

    @Bean
    SprintLookup sprintLookup(WorkspaceAccess access, SprintRepositoryPort sprintRepository) {
        return new SprintLookup(access, sprintRepository);
    }

    @Bean
    SprintViews sprintViews(BoardRepositoryPort boardRepository, StoryRepositoryPort storyRepository) {
        return new SprintViews(boardRepository, storyRepository);
    }

    @Bean
    ListSprintsUseCase listSprintsUseCase(WorkspaceAccess access, SprintRepositoryPort sprintRepository, SprintViews views) {
        return new ListSprintsService(access, sprintRepository, views);
    }

    @Bean
    GetSprintUseCase getSprintUseCase(SprintLookup sprints, SprintViews views) {
        return new GetSprintService(sprints, views);
    }

    @Bean
    CreateSprintUseCase createSprintUseCase(WorkspaceAccess access, SprintRepositoryPort sprintRepository, SprintViews views) {
        return new CreateSprintService(access, sprintRepository, views);
    }

    @Bean
    UpdateSprintUseCase updateSprintUseCase(SprintLookup sprints, SprintRepositoryPort sprintRepository, SprintViews views) {
        return new UpdateSprintService(sprints, sprintRepository, views);
    }

    @Bean
    StartSprintUseCase startSprintUseCase(SprintLookup sprints,
                                          SprintRepositoryPort sprintRepository,
                                          StoryRepositoryPort storyRepository,
                                          SprintViews views,
                                          SprintSnapshots snapshots,
                                          WorkspaceEvents workspaceEvents) {
        return new StartSprintService(sprints, sprintRepository, storyRepository, views, snapshots, workspaceEvents);
    }

    @Bean
    CloseSprintUseCase closeSprintUseCase(SprintLookup sprints,
                                          SprintRepositoryPort sprintRepository,
                                          StoryRepositoryPort storyRepository,
                                          SprintViews views,
                                          SprintSnapshots snapshots,
                                          WorkspaceEvents workspaceEvents) {
        return new CloseSprintService(sprints, sprintRepository, storyRepository, views, snapshots, workspaceEvents);
    }

    @Bean
    SprintSnapshots sprintSnapshots(StoryRepositoryPort storyRepository,
                                    SprintSnapshotRepositoryPort snapshotRepository,
                                    SprintViews views,
                                    Clock clock,
                                    SprintProperties properties) {
        return new SprintSnapshots(storyRepository, snapshotRepository, views, clock, properties.timeZone());
    }

    @Bean
    GetSprintMetricsUseCase getSprintMetricsUseCase(SprintLookup sprints,
                                                    SprintSnapshotRepositoryPort snapshotRepository,
                                                    SprintSnapshots snapshots) {
        return new GetSprintMetricsService(sprints, snapshotRepository, snapshots);
    }

    @Bean
    GetVelocityUseCase getVelocityUseCase(WorkspaceAccess access,
                                          SprintRepositoryPort sprintRepository,
                                          SprintSnapshotRepositoryPort snapshotRepository) {
        return new GetVelocityService(access, sprintRepository, snapshotRepository);
    }

    @Bean
    RecordSprintSnapshotsUseCase recordSprintSnapshotsUseCase(SprintRepositoryPort sprintRepository, SprintSnapshots snapshots) {
        return new RecordSprintSnapshotsService(sprintRepository, snapshots);
    }

    @Bean
    DeleteSprintUseCase deleteSprintUseCase(SprintLookup sprints, SprintRepositoryPort sprintRepository, WorkspaceEvents workspaceEvents) {
        return new DeleteSprintService(sprints, sprintRepository, workspaceEvents);
    }

    @Bean
    PlanStoryUseCase planStoryUseCase(StoryLookup stories, SprintLookup sprints, StoryRepositoryPort storyRepository, WorkspaceEvents workspaceEvents) {
        return new PlanStoryService(stories, sprints, storyRepository, workspaceEvents);
    }

    @Bean
    OpenRealtimeChannelUseCase openRealtimeChannelUseCase(WorkspaceAccess access,
                                                          RealtimeChannelPort channel,
                                                          Presences presences,
                                                          WorkspaceEventPort workspaceEvents) {
        return new OpenRealtimeChannelService(access, channel, presences, workspaceEvents);
    }

    @Bean
    Presences presences(PresenceRegistryPort registry,
                        RealtimePublisherPort publisher,
                        UserRepositoryPort userRepository,
                        Clock clock,
                        RealtimeProperties properties) {
        return new Presences(registry, publisher, userRepository, clock, new Presences.Settings(properties.presenceTimeout(),
                properties.disconnectGrace(), properties.maxStreamsPerUser(), properties.maxStreamsPerWorkspace()));
    }

    @Bean
    SendPresenceHeartbeatUseCase sendPresenceHeartbeatUseCase(WorkspaceAccess access, PresenceRegistryPort registry, Presences presences) {
        return new SendPresenceHeartbeatService(access, registry, presences);
    }

    @Bean
    DisconnectPresenceSessionUseCase disconnectPresenceSessionUseCase(Presences presences) {
        return new DisconnectPresenceSessionService(presences);
    }

    @Bean
    PersonalAccessTokenCodecPort personalAccessTokenCodecPort() {
        return new SecurePersonalAccessTokenCodec();
    }

    @Bean
    ExpirePresenceUseCase expirePresenceUseCase(Presences presences) {
        return new ExpirePresenceService(presences);
    }

    @Bean
    CreatePersonalAccessTokenUseCase createPersonalAccessTokenUseCase(PersonalAccessTokenRepositoryPort repository,
                                                                      PersonalAccessTokenCodecPort codec,
                                                                      Clock clock) {
        return new CreatePersonalAccessTokenService(repository, codec, clock);
    }

    @Bean
    ListPersonalAccessTokensUseCase listPersonalAccessTokensUseCase(PersonalAccessTokenRepositoryPort repository) {
        return new ListPersonalAccessTokensService(repository);
    }

    @Bean
    RevokePersonalAccessTokenUseCase revokePersonalAccessTokenUseCase(PersonalAccessTokenRepositoryPort repository,
                                                                      Clock clock) {
        return new RevokePersonalAccessTokenService(repository, clock);
    }

    @Bean
    AuthenticatePersonalAccessTokenUseCase authenticatePersonalAccessTokenUseCase(PersonalAccessTokenRepositoryPort repository,
                                                                                  PersonalAccessTokenCodecPort codec,
                                                                                  Clock clock) {
        return new AuthenticatePersonalAccessTokenService(repository, codec, clock);
    }

    @Bean
    RecordAgentConnectionUseCase recordAgentConnectionUseCase(AgentConnectionRepositoryPort connections, Clock clock) {
        return new RecordAgentConnectionService(connections, clock);
    }

    @Bean
    ListAgentConnectionsUseCase listAgentConnectionsUseCase(PersonalAccessTokenRepositoryPort tokens,
                                                            AgentConnectionRepositoryPort connections,
                                                            Clock clock) {
        return new ListAgentConnectionsService(tokens, connections, clock);
    }
}
