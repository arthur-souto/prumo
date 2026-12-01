package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import io.github.arthursouto.prumo.application.port.in.AcceptInviteUseCase;
import io.github.arthursouto.prumo.application.port.in.GetInviteByTokenUseCase;
import io.github.arthursouto.prumo.application.port.in.command.AcceptInviteCommand;
import io.github.arthursouto.prumo.application.port.in.command.GetInviteByTokenQuery;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.api.InviteApi;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.AcceptedInviteResponse;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.InvitePreviewResponse;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.InviteTokenRequest;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class InviteController implements InviteApi {

    private final GetInviteByTokenUseCase getInvite;
    private final AcceptInviteUseCase acceptInvite;

    public InviteController(GetInviteByTokenUseCase getInvite, AcceptInviteUseCase acceptInvite) {
        this.getInvite = getInvite;
        this.acceptInvite = acceptInvite;
    }

    @Override
    public InvitePreviewResponse lookup(InviteTokenRequest request) {
        return InvitePreviewResponse.from(getInvite.execute(new GetInviteByTokenQuery(request.token())));
    }

    @Override
    public AcceptedInviteResponse accept(Authentication authentication, InviteTokenRequest request) {
        return AcceptedInviteResponse.from(acceptInvite.execute(
                new AcceptInviteCommand(UUID.fromString(authentication.getName()), request.token())));
    }
}
