package cloud.picon.backend;

import cloud.picon.backend.domain.contest.scheduler.ContestStatusScheduler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class BackendApplicationTests {

	@Test
	void contextLoads(@Autowired ApplicationContext context, @Autowired Clock clock) {
		assertThat(context.getBeansOfType(Clock.class)).containsOnlyKeys("applicationClock");
		assertThat(clock).isEqualTo(Clock.systemUTC());
		assertThat(context.getBeansOfType(ContestStatusScheduler.class)).isEmpty();
	}

}
