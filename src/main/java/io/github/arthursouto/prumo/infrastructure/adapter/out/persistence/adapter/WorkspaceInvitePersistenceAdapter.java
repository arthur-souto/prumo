package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.adapter;

import io.github.arthursouto.prumo.application.port.out.WorkspaceInviteRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.ConflictException;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceInvite;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceMember;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa.WorkspaceInviteJpaRepository;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa.WorkspaceMemberJpaRepository;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.mapper.WorkspaceInviteMapper;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.mapper.WorkspaceMapper;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class WorkspaceInvitePersistenceAdapter implements WorkspaceInviteRepositoryPort {

    private static final String OPEN_EMAIL_CONSTRAINT = "uq_workspace_invites_open_email";

    private final WorkspaceInviteJpaRepository inviteRepository;
    private final WorkspaceMemberJpaRepository memberRepository;

    public WorkspaceInvitePersistenceAdapter(WorkspaceInviteJpaRepository inviteRepository,
                                             WorkspaceMemberJpaRepository memberRepository) {
        this.inviteRepository = inviteRepository;
        this.memberRepository = memberRepository;
    }

    @Override
    @Transactional
    public WorkspaceInvite save(WorkspaceInvite invite) {
        try {
            return WorkspaceInviteMapper.toDomain(inviteRepository.saveAndFlush(WorkspaceInviteMapper.toEntity(invite)));
        } catch (DataIntegrityViolationException exception) {
            String cause = String.valueOf(NestedExceptionUtils.getMostSpecificCause(exception).getMessage());

            if (cause.contains(OPEN_EMAIL_CONSTRAINT)) {
                throw new ConflictException("This e-mail already has an open invite in the workspace");
            }

            throw exception;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<WorkspaceInvite> findById(UUID id) {
        return inviteRepository.findById(id).map(WorkspaceInviteMapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<WorkspaceInvite> findByTokenHash(String tokenHash) {
        return inviteRepository.findByTokenHash(tokenHash).map(WorkspaceInviteMapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkspaceInvite> findOpenByWorkspaceId(UUID workspaceId) {
        return inviteRepository.findByWorkspaceIdAndAcceptedAtIsNullAndRevokedAtIsNullOrderByCreatedAtDesc(workspaceId).stream()
                .map(WorkspaceInviteMapper::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsOpenForEmail(UUID workspaceId, String email) {
        return inviteRepository.existsByWorkspaceIdAndEmailAndAcceptedAtIsNullAndRevokedAtIsNull(workspaceId, email);
    }

    @Override
    @Transactional
    public boolean accept(WorkspaceInvite accepted, WorkspaceMember member) {
        int updated = inviteRepository.markAccepted(accepted.getId(), accepted.getTokenHash(), accepted.getAcceptedBy(),
                accepted.getAcceptedAt());

        if (updated == 0) {
            return false;
        }

        memberRepository.saveAndFlush(WorkspaceMapper.toEntity(member));

        return true;
    }

    @Override
    @Transactional
    public boolean revoke(WorkspaceInvite revoked) {
        return inviteRepository.markRevoked(revoked.getId(), revoked.getRevokedAt()) == 1;
    }

    @Override
    @Transactional
    public boolean reissue(WorkspaceInvite reissued) {
        return inviteRepository.rotateToken(reissued.getId(), reissued.getTokenHash(), reissued.getExpiresAt()) == 1;
    }
}
