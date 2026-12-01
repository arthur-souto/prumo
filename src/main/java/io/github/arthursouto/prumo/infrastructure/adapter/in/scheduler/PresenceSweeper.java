package io.github.arthursouto.prumo.infrastructure.adapter.in.scheduler;

import io.github.arthursouto.prumo.application.port.in.ExpirePresenceUseCase;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.realtime.sweeper", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PresenceSweeper {

    private final ExpirePresenceUseCase expirePresence;

    public PresenceSweeper(ExpirePresenceUseCase expirePresence) {
        this.expirePresence = expirePresence;
    }

    @Scheduled(fixedDelayString = "${app.realtime.sweep-interval:5s}", initialDelayString = "${app.realtime.sweep-interval:5s}")
    public void sweep() {
        expirePresence.execute();
    }
}
