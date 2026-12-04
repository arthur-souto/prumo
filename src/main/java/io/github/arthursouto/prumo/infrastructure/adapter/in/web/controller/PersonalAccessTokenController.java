package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import io.github.arthursouto.prumo.application.port.in.CreatePersonalAccessTokenUseCase;
import io.github.arthursouto.prumo.application.port.in.ListPersonalAccessTokensUseCase;
import io.github.arthursouto.prumo.application.port.in.RevokePersonalAccessTokenUseCase;
import io.github.arthursouto.prumo.application.port.in.command.CreatePersonalAccessTokenCommand;
import io.github.arthursouto.prumo.application.port.in.command.ListPersonalAccessTokensQuery;
import io.github.arthursouto.prumo.application.port.in.command.RevokePersonalAccessTokenCommand;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.api.PersonalAccessTokenApi;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.CreatePersonalAccessTokenRequest;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.CreatedPersonalAccessTokenResponse;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.PersonalAccessTokenResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class PersonalAccessTokenController implements PersonalAccessTokenApi {

    private final CreatePersonalAccessTokenUseCase createToken;
    private final ListPersonalAccessTokensUseCase listTokens;
    private final RevokePersonalAccessTokenUseCase revokeToken;

    public PersonalAccessTokenController(CreatePersonalAccessTokenUseCase createToken,
                                         ListPersonalAccessTokensUseCase listTokens,
                                         RevokePersonalAccessTokenUseCase revokeToken) {
        this.createToken = createToken;
        this.listTokens = listTokens;
        this.revokeToken = revokeToken;
    }

    @Override
    public ResponseEntity<CreatedPersonalAccessTokenResponse> create(Authentication authentication,
                                                                     CreatePersonalAccessTokenRequest request) {
        CreatedPersonalAccessTokenResponse created = CreatedPersonalAccessTokenResponse.from(createToken.execute(
                new CreatePersonalAccessTokenCommand(userId(authentication), request.name(), request.scope(),
                        request.expiresInDays())));

        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @Override
    public List<PersonalAccessTokenResponse> list(Authentication authentication) {
        return listTokens.execute(new ListPersonalAccessTokensQuery(userId(authentication))).stream()
                .map(PersonalAccessTokenResponse::from)
                .toList();
    }

    @Override
    public ResponseEntity<Void> revoke(Authentication authentication, UUID id) {
        revokeToken.execute(new RevokePersonalAccessTokenCommand(userId(authentication), id));

        return ResponseEntity.noContent().build();
    }

    private static UUID userId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
