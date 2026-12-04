package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.command.CreatePersonalAccessTokenCommand;
import io.github.arthursouto.prumo.application.port.in.result.CreatedPersonalAccessToken;
import io.github.arthursouto.prumo.application.port.out.PersonalAccessTokenCodecPort;
import io.github.arthursouto.prumo.application.port.out.PersonalAccessTokenRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.model.auth.PersonalAccessToken;
import io.github.arthursouto.prumo.domain.model.auth.TokenScope;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreatePersonalAccessTokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");
    private static final UUID USER = UUID.randomUUID();
    private static final String RAW = PersonalAccessToken.PREFIX + "abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG";

    @Mock
    private PersonalAccessTokenRepositoryPort repository;

    @Mock
    private PersonalAccessTokenCodecPort codec;

    private CreatePersonalAccessTokenService service;

    @BeforeEach
    void setUp() {
        service = new CreatePersonalAccessTokenService(repository, codec, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void storesOnlyTheHashAndReturnsTheTokenOnce() {
        when(repository.countActiveByUserId(USER, NOW)).thenReturn(0L);
        when(codec.generate()).thenReturn(RAW);
        when(codec.hash(RAW)).thenReturn("hash");
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CreatedPersonalAccessToken created = service.execute(
                new CreatePersonalAccessTokenCommand(USER, "Claude Code", TokenScope.READ, 90));

        assertThat(created.rawToken()).isEqualTo(RAW);
        assertThat(created.token().getTokenHash()).isEqualTo("hash");
        assertThat(created.token().getExpiresAt()).isEqualTo(NOW.plusSeconds(90L * 24 * 3600));
    }

    @Test
    void refusesTheTwentyFirstActiveToken() {
        when(repository.countActiveByUserId(USER, NOW)).thenReturn(20L);

        assertThatThrownBy(() -> service.execute(new CreatePersonalAccessTokenCommand(USER, "x", TokenScope.READ, null)))
                .isInstanceOf(BusinessRuleException.class);
        verify(repository, never()).save(any());
    }
}