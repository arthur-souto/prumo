package io.github.arthursouto.prumo.infrastructure.adapter.in.web.security.provider;

import io.github.arthursouto.prumo.application.exceptions.InvalidPersonalAccessTokenException;
import io.github.arthursouto.prumo.application.port.in.AuthenticatePersonalAccessTokenUseCase;
import io.github.arthursouto.prumo.application.port.in.command.AuthenticatePersonalAccessTokenCommand;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.security.auth.PersonalAccessTokenAuthentication;
import org.jspecify.annotations.NonNull;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.BearerTokenAuthenticationToken;

public class PersonalAccessTokenAuthenticationProvider implements AuthenticationProvider {

    private final AuthenticatePersonalAccessTokenUseCase authenticate;

    public PersonalAccessTokenAuthenticationProvider(AuthenticatePersonalAccessTokenUseCase authenticate) {
        this.authenticate = authenticate;
    }

    @Override
    public Authentication authenticate(@NonNull Authentication authentication) {
        String token = ((BearerTokenAuthenticationToken) authentication).getToken();

        try {
            return new PersonalAccessTokenAuthentication(
                    authenticate.execute(new AuthenticatePersonalAccessTokenCommand(token)));
        } catch (InvalidPersonalAccessTokenException exception) {
            throw new InvalidBearerTokenException(exception.getMessage());
        }
    }

    @Override
    public boolean supports(@NonNull Class<?> authentication) {
        return BearerTokenAuthenticationToken.class.isAssignableFrom(authentication);
    }
}