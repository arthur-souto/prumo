package io.github.arthursouto.prumo.application.usecase;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

/** Generates storage keys on the server, as {@code year/month/uuid.extension}. The client's file name is never used. */
public class EvidenceKeys {

    private final Clock clock;

    public EvidenceKeys(Clock clock) {
        this.clock = clock;
    }

    public String next(String extension) {
        LocalDate today = LocalDate.now(clock);

        return "%d/%02d/%s.%s".formatted(today.getYear(), today.getMonthValue(), UUID.randomUUID(), extension);
    }
}
