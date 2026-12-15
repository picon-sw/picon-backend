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
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.scheduling.support.SimpleTriggerContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.convention.TestBean;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:contest-ready;MODE=MySQL;NON_KEYWORDS=MEMBER",
        "app.contest.scheduling-enabled=true"
})
@ActiveProfiles("test")
class ContestStatusSchedulerIntegrationTest {
    @TestBean(name = "applicationClock", enforceOverride = true)
    Clock fixedClock;

    static Clock fixedClock() {
        return Clock.fixed(Instant.parse("2026-12-15T15:00:00Z"), ZoneOffset.UTC);
    }

    @TestConfiguration
    static class Fixtures {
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
        assertThat(tasks.getScheduledTasks())
                .filteredOn(task -> task.toString().contains("ContestStatusScheduler.synchronize"))
                .singleElement().satisfies(task -> {
                    CronTask cron = (CronTask) task.getTask();
                    assertThat(cron.getExpression()).isEqualTo("0 0 0 * * *");
                    assertThat(ZoneId.systemDefault().normalized()).isEqualTo(ZoneOffset.UTC);
                    var context = new SimpleTriggerContext(fixedClock);
                    assertThat(cron.getTrigger().nextExecution(context))
                            .isEqualTo(Instant.parse("2026-12-16T15:00:00Z"));
                });
    }
}
