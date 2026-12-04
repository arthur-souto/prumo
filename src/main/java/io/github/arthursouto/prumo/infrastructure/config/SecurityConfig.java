package io.github.arthursouto.prumo.infrastructure.config;

import io.github.arthursouto.prumo.infrastructure.adapter.in.web.security.filter.AgentConnectionFilter;
import io.github.arthursouto.prumo.application.port.in.RecordAgentConnectionUseCase;
import org.springframework.beans.factory.annotation.Value;
import io.github.arthursouto.prumo.application.port.in.AuthenticateUserUseCase;
import io.github.arthursouto.prumo.application.port.in.IssueTokensUseCase;
import io.github.arthursouto.prumo.application.port.in.LinkOAuthIdentityUseCase;
import io.github.arthursouto.prumo.application.port.in.StartOAuthLoginUseCase;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.security.filter.JsonLoginFilter;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.security.handler.LoginFailureHandler;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.security.handler.LoginSuccessHandler;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.security.handler.OAuthLoginFailureHandler;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.security.handler.OAuthLoginSuccessHandler;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.security.oauth.LinkTokenAuthorizationRequestResolver;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.security.provider.LocalAuthenticationProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import tools.jackson.databind.json.JsonMapper;
import io.github.arthursouto.prumo.application.port.in.AuthenticatePersonalAccessTokenUseCase;
import io.github.arthursouto.prumo.domain.model.auth.PersonalAccessToken;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.security.provider.PersonalAccessTokenAuthenticationProvider;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authentication.AuthenticationManagerResolver;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;

import java.time.Clock;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /** Only a browser session (JWT, which carries ROLE_*) reaches these; a personal access token gets 403. */
    private static final String[] ACCOUNT_ROUTES = {
            "/api/v1/users/**",
            "/api/v1/github/**",
            "/api/v1/invites/**"
    };

    private static final String[] SWAGGER_ROUTES = {
            "/swagger-ui.html",
            "/swagger-ui/**",
            "/v3/api-docs",
            "/v3/api-docs/**"
    };

    private static final String[] LOGIN_ROUTES = {
            "/login",
            "/login/**",
            "/oauth2/**"
    };

    private static final String[] ACTUATOR_ROUTES = {
            "/actuator",
            "/actuator/**"
    };

    private static final String[] AUTH_ROUTES = {
            "/api/v1/auth/register",
            "/api/v1/auth/login",
            "/api/v1/auth/refresh",
            "/api/v1/auth/logout",
            "/api/v1/auth/oauth/exchange",
            "/.well-known/jwks.json"
    };

    private static final String[] PUBLIC_ROUTES = {
            "/api/v1/public/**"
    };

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            AuthenticateUserUseCase authenticateUser,
                                            IssueTokensUseCase issueTokens,
                                            StartOAuthLoginUseCase startOAuthLogin,
                                            LinkOAuthIdentityUseCase linkOAuthIdentity,
                                            ObjectProvider<ClientRegistrationRepository> clientRegistrationProvider,
                                            OAuth2UserService<OAuth2UserRequest, OAuth2User> oauth2UserService,
                                            OAuthProperties oauthProperties,
                                            JsonMapper jsonMapper,
                                            Clock clock,
                                            JwtDecoder jwtDecoder,
                                            AuthenticatePersonalAccessTokenUseCase authenticatePersonalAccessTokenUseCase,
                                            RecordAgentConnectionUseCase recordAgentConnection,
                                            @Value("${spring.ai.mcp.server.streamable-http.mcp-endpoint:/mcp}") String mcpEndpoint
    ) {
        AuthenticationManager authenticationManager = new ProviderManager(
                new LocalAuthenticationProvider(authenticateUser)
        );
        JsonLoginFilter loginFilter = new JsonLoginFilter(
                authenticationManager,
                jsonMapper,
                new LoginSuccessHandler(jsonMapper, issueTokens, clock),
                new LoginFailureHandler(jsonMapper)
        );

        JwtGrantedAuthoritiesConverter authoritiesConverter = new JwtGrantedAuthoritiesConverter();
        authoritiesConverter.setAuthoritiesClaimName("roles");
        authoritiesConverter.setAuthorityPrefix("");
        JwtAuthenticationConverter jwtConverter = new JwtAuthenticationConverter();
        jwtConverter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);

        JwtAuthenticationProvider jwtProvider = new JwtAuthenticationProvider(jwtDecoder);
        jwtProvider.setJwtAuthenticationConverter(jwtConverter);
        AuthenticationManager jwtManager = new ProviderManager(jwtProvider);
        AuthenticationManager tokenManager = new ProviderManager(
                new PersonalAccessTokenAuthenticationProvider(authenticatePersonalAccessTokenUseCase));
        BearerTokenResolver bearerTokens = new DefaultBearerTokenResolver();
        AuthenticationManagerResolver<HttpServletRequest> managers = request -> {
            String token = bearerTokens.resolve(request);
            return token != null && token.startsWith(PersonalAccessToken.PREFIX) ? tokenManager : jwtManager;
        };


        http
                .addFilterBefore(loginFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(new AgentConnectionFilter(recordAgentConnection, jsonMapper, mcpEndpoint),
                        BearerTokenAuthenticationFilter.class)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(SWAGGER_ROUTES).permitAll()
                        .requestMatchers(LOGIN_ROUTES).permitAll()
                        .requestMatchers(ACTUATOR_ROUTES).permitAll()
                        .requestMatchers(AUTH_ROUTES).permitAll()
                        .requestMatchers(PUBLIC_ROUTES).permitAll()
                        .requestMatchers(ACCOUNT_ROUTES).hasAnyAuthority("ROLE_USER", "ROLE_ADMIN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .authenticationManagerResolver(managers))
                .exceptionHandling(exceptions -> exceptions.defaultAuthenticationEntryPointFor(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                        PathPatternRequestMatcher.withDefaults().matcher("/api/**")
                ));

        ClientRegistrationRepository clientRegistrations = clientRegistrationProvider.getIfAvailable();

        if (clientRegistrations != null) {
            http.oauth2Login(oauth -> oauth
                            .authorizationEndpoint(endpoint -> endpoint.authorizationRequestResolver(
                                    new LinkTokenAuthorizationRequestResolver(clientRegistrations, "/oauth2/authorization")
                            ))
                            .userInfoEndpoint(userInfo -> userInfo.userService(oauth2UserService))
                            .successHandler(new OAuthLoginSuccessHandler(
                                    startOAuthLogin,
                                    linkOAuthIdentity,
                                    oauthProperties.frontendCallbackUrl()
                            ))
                            .failureHandler(new OAuthLoginFailureHandler(oauthProperties.frontendCallbackUrl())));
        }

        return http.build();
    }
}
