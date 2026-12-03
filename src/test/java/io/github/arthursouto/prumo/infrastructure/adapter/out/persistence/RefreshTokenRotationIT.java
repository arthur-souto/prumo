package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence;

import io.github.arthursouto.prumo.domain.model.auth.RefreshToken;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.adapter.RefreshTokenPersistenceAdapter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(RefreshTokenPersistenceAdapter.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class RefreshTokenRotationIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private RefreshTokenPersistenceAdapter tokens;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void onlyOneOfManySimultaneousRotationsOfTheSameTokenWins() throws Exception {
        UUID userId = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, name, email, role, enabled, created_at, updated_at) VALUES (?, 'U', ?, 'USER', true, now(), now())",
                userId, userId + "@test.dev");
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        UUID familyId = UUID.randomUUID();
        tokens.save(RefreshToken.issue(userId, familyId, "current", now, now.plusSeconds(60)));
        int requests = 8;
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();

        try (var executor = Executors.newFixedThreadPool(requests)) {
            for (int index = 0; index < requests; index++) {
                RefreshToken current = tokens.findByTokenHash("current").orElseThrow();
                RefreshToken next = RefreshToken.issue(userId, familyId, "next-" + index, now, now.plusSeconds(60));
                current.revoke(now);
                results.add(executor.submit(() -> {
                    start.await();
                    return tokens.rotate(current, next);
                }));
            }

            start.countDown();
        }

        List<Boolean> outcomes = new ArrayList<>();
        for (Future<Boolean> result : results) {
            outcomes.add(result.get());
        }

        assertThat(outcomes).containsOnlyOnce(true);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM refresh_tokens WHERE family_id = ? AND revoked_at IS NULL", Integer.class, familyId))
                .isEqualTo(1);
    }
}
