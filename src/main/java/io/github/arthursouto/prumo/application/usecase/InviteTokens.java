package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.out.InviteTokenCodecPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceInviteRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceInvite;

import java.util.Optional;

/** Finds an invite by the plain token of its link, through the hash. Any miss is the same generic 404. */
public class InviteTokens {

    private final WorkspaceInviteRepositoryPort inviteRepository;
    private final InviteTokenCodecPort tokenCodec;

    public InviteTokens(WorkspaceInviteRepositoryPort inviteRepository, InviteTokenCodecPort tokenCodec) {
        this.inviteRepository = inviteRepository;
        this.tokenCodec = tokenCodec;
    }

    public WorkspaceInvite find(String token) {
        return Optional.ofNullable(token)
                .filter(value -> !value.isBlank())
                .flatMap(value -> inviteRepository.findByTokenHash(tokenCodec.hash(value)))
                .orElseThrow(InviteTokens::notFound);
    }

    public static ResourceNotFoundException notFound() {
        return new ResourceNotFoundException("Invite not found");
    }
}
