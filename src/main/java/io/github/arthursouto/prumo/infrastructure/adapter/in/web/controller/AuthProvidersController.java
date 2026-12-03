package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuthProvidersController {

    private final boolean github;

    public AuthProvidersController(ObjectProvider<ClientRegistrationRepository> clientRegistrations) {
        this.github = clientRegistrations.getIfAvailable() != null;
    }

    @GetMapping("/api/v1/public/auth-providers")
    public AuthProviders providers() {
        return new AuthProviders(github);
    }

    public record AuthProviders(boolean github) {
    }
}
