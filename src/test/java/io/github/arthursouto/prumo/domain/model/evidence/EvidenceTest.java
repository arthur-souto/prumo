package io.github.arthursouto.prumo.domain.model.evidence;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class EvidenceTest {

    private final UUID author = UUID.randomUUID();

    private Evidence evidence(UUID criterionId) {
        return Evidence.create(UUID.randomUUID(), UUID.randomUUID(), null, criterionId, "2026/11/a.png", "image/png", 10, "ab".repeat(32), author);
    }

    @Test
    void aNewEvidenceGetsItsOwnIdAndCreationTime() {
        Evidence first = evidence(null);
        Evidence second = evidence(null);

        assertThat(first.getId()).isNotEqualTo(second.getId());
        assertThat(first.getCreatedAt()).isNotNull();
        assertThat(first.getStorageKey()).isEqualTo("2026/11/a.png");
    }

    @Test
    void linkingReportsWhetherTheCriterionChanged() {
        UUID criterion = UUID.randomUUID();
        Evidence evidence = evidence(null);

        assertThat(evidence.linkTo(criterion)).isTrue();
        assertThat(evidence.getCriterionId()).isEqualTo(criterion);
        assertThat(evidence.linkTo(criterion)).isFalse();
        assertThat(evidence.linkTo(null)).isTrue();
        assertThat(evidence.getCriterionId()).isNull();
        assertThat(evidence.linkTo(null)).isFalse();
    }

    @Test
    void onlyTheAuthorUploadedItAndARemovedAccountUploadedNothing() {
        assertThat(evidence(null).isUploadedBy(author)).isTrue();
        assertThat(evidence(null).isUploadedBy(UUID.randomUUID())).isFalse();

        Evidence orphan = Evidence.restore(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, null, "k", "image/png", 1, "x", null, null, false);
        assertThat(orphan.isUploadedBy(author)).isFalse();
    }
}
