package cloud.picon.backend.domain.contest.scheduler;

import cloud.picon.backend.domain.contest.service.ContestStatusTransitionService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "app.contest.scheduling-enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class ContestStatusScheduler {
    private final ContestStatusTransitionService transitions;

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(initialDelay = 1, fixedRate = 1, timeUnit = TimeUnit.MINUTES)
    public void synchronize() {
        transitions.synchronize();
    }
}
