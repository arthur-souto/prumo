package io.github.arthursouto.prumo.infrastructure.config;

import io.github.arthursouto.prumo.infrastructure.adapter.in.web.security.oauth.GithubOAuth2UserService;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties({OAuthProperties.class, GithubLoginProperties.class})
public class OAuthConfig {

    @Bean
    @Conditional(GithubLoginConfigured.class)
    ClientRegistrationRepository clientRegistrationRepository(GithubLoginProperties properties) {
        Assert.hasText(properties.clientSecret(), "GITHUB_CLIENT_SECRET is required when GITHUB_CLIENT_ID is set");

        return new InMemoryClientRegistrationRepository(CommonOAuth2Provider.GITHUB
                .getBuilder("github")
                .clientId(properties.clientId())
                .clientSecret(properties.clientSecret())
                .scope("read:user", "user:email")
                .redirectUri(properties.redirectUri())
                .build());
    }

    static class GithubLoginConfigured implements Condition {

        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return StringUtils.hasText(context.getEnvironment().getProperty("app.oauth.github.client-id"));
        }
    }

    @Bean
    OAuth2UserService<OAuth2UserRequest, OAuth2User> githubOAuth2UserService(OAuthProperties properties) {
        return new GithubOAuth2UserService(
                new DefaultOAuth2UserService(),
                RestClient.builder().baseUrl(properties.githubApiUrl()).build()
        );
    }
}
