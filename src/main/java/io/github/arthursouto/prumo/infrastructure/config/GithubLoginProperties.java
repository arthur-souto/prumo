package io.github.arthursouto.prumo.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.oauth.github")
public record GithubLoginProperties(String clientId, String clientSecret, String redirectUri) {
}
