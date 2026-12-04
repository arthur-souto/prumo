package io.github.arthursouto.prumo.infrastructure.adapter.in.web.security.auth;

import io.github.arthursouto.prumo.application.port.in.result.TokenCaller;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;
import java.util.UUID;

public class PersonalAccessTokenAuthentication extends AbstractAuthenticationToken {

    private final TokenCaller caller;

    public PersonalAccessTokenAuthentication(TokenCaller caller) {
        super(List.of(new SimpleGrantedAuthority(caller.scope().authority())));
        this.caller = caller;
        setAuthenticated(true);
    }

    @Override
    public Object getCredentials() {
        return null;
    }

    @Override
    public Object getPrincipal() {
        return caller.userId();
    }

    @Override
    public String getName() {
        return caller.userId().toString();
    }

    public UUID tokenId() {
        return caller.tokenId();
    }
}