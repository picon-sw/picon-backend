package cloud.picon.backend.domain.contest;

import cloud.picon.backend.domain.contest.entity.Contest;
import cloud.picon.backend.domain.contest.entity.ContestStatus;
import cloud.picon.backend.domain.contest.repository.ContestRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.test.context.ActiveProfiles;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:contest-ready;MODE=MySQL;NON_KEYWORDS=MEMBER",
        "app.contest.scheduling-enabled=true"
})
@ActiveProfiles("test")
class ContestStatusSchedulerIntegrationTest {
    @TestConfiguration
    static class Fixtures {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2026-12-15T15:00:00Z"), ZoneOffset.UTC);
        }

        @Bean
        ApplicationRunner beforeReady(ContestRepository contests) {
            return args -> {
                var day = LocalDate.of(2026, 12, 15);
                contests.save(new Contest("Missed", "Snow", day, day, null, ContestStatus.UPCOMING));
            };
        }
    }

    @Test
    void readyEventRecoversMissedRoundAndRegistersPeriodicTask(
            @Autowired ContestRepository contests, @Autowired ScheduledTaskHolder tasks) {
        assertThat(contests.findAll()).extracting(Contest::getStatus).containsExactly(ContestStatus.CLOSED);
        assertThat(tasks.getScheduledTasks()).anyMatch(task ->
                task.toString().contains("ContestStatusScheduler.synchronize"));
    }
}
