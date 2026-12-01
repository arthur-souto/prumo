package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.result.InviteView;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.domain.model.user.User;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceInvite;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Turns invites into views with the inviter's name, looking each inviter up once. */
public class InviteViews {

    private final UserRepositoryPort userRepository;

    public InviteViews(UserRepositoryPort userRepository) {
        this.userRepository = userRepository;
    }

    public InviteView view(WorkspaceInvite invite, Instant now) {
        return views(List.of(invite), now).get(0);
    }

    public List<InviteView> views(List<WorkspaceInvite> invites, Instant now) {
        Map<UUID, Optional<String>> names = new HashMap<>();

        return invites.stream()
                .map(invite -> new InviteView(
                        invite.getId(),
                        invite.getEmail(),
                        invite.getRole(),
                        invite.stateAt(now),
                        invite.getInvitedBy(),
                        invite.getInvitedBy() == null ? null : names.computeIfAbsent(invite.getInvitedBy(), this::nameOf).orElse(null),
                        invite.getCreatedAt(),
                        invite.getExpiresAt()))
                .toList();
    }

    public Optional<String> nameOf(UUID userId) {
        return userId == null ? Optional.empty() : userRepository.findById(userId).map(User::getName);
    }
}
