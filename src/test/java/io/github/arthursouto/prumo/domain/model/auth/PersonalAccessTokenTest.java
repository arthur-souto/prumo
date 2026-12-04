package io.github.arthursouto.prumo.domain.model.auth;

import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PersonalAccessTokenTest {

    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");
    private static final String RAW = PersonalAccessToken.PREFIX + "abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG";

    private static PersonalAccessToken issue(Instant expiresAt) {
        return PersonalAccessToken.issue(UUID.randomUUID(), " Claude Code ", RAW, "hash", TokenScope.READ, NOW, expiresAt);
    }

    @Test
    void keepsTheTrimmedNameAndTheLastFourCharactersAsHint() {
        PersonalAccessToken token = issue(null);

        assertThat(token.getName()).isEqualTo("Claude Code");
        assertThat(token.getTokenHint()).isEqualTo("DEFG");
    }

    @Test
    void isActiveUntilItExpiresOrIsRevoked() {
        PersonalAccessToken expiring = issue(NOW.plusSeconds(60));
        PersonalAccessToken forever = issue(null);

        assertThat(expiring.isActive(NOW)).isTrue();
        assertThat(expiring.isActive(NOW.plusSeconds(60))).isFalse();

        forever.revoke(NOW);
        assertThat(forever.isActive(NOW.plusSeconds(1))).isFalse();
    }

    @Test
    void writesTheLastUseAtMostOncePerMinute() {
        PersonalAccessToken token = issue(null);
        assertThat(token.shouldTouch(NOW)).isTrue();

        token.touch(NOW);
        assertThat(token.shouldTouch(NOW.plusSeconds(59))).isFalse();
        assertThat(token.shouldTouch(NOW.plusSeconds(60))).isTrue();
    }

    @Test
    void refusesABlankNameOrAPastExpiry() {
        assertThatThrownBy(() -> PersonalAccessToken.issue(UUID.randomUUID(), "  ", RAW, "h", TokenScope.READ, NOW, null))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> issue(NOW))
                .isInstanceOf(BusinessRuleException.class);
    }
}