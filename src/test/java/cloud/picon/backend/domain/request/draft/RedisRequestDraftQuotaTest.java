package cloud.picon.backend.domain.request.draft;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class RedisRequestDraftQuotaTest {

    private final StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final RedisRequestDraftQuota quota = new RedisRequestDraftQuota(redisTemplate);
    private final String key = "request-draft:7:" + LocalDate.now(ZoneId.of("Asia/Seoul"));

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(values);
    }

    @Test
    void firstCallOfTheDaySetsExpiry() {
        when(values.increment(key)).thenReturn(1L);

        assertThat(quota.tryAcquire(7, 20)).isTrue();
        verify(redisTemplate).expire(key, Duration.ofDays(2));
    }

    @Test
    void allowsUpToTheLimitWithoutResettingExpiry() {
        when(values.increment(key)).thenReturn(20L);

        assertThat(quota.tryAcquire(7, 20)).isTrue();
        verify(redisTemplate, never()).expire(anyString(), any(Duration.class));
    }

    @Test
    void rejectsAfterTheLimit() {
        when(values.increment(key)).thenReturn(21L);

        assertThat(quota.tryAcquire(7, 20)).isFalse();
    }

    @Test
    void failsWhenRedisReturnsNoCount() {
        when(values.increment(key)).thenReturn(null);

        assertThatThrownBy(() -> quota.tryAcquire(7, 20)).isInstanceOf(IllegalStateException.class);
    }
}
