package cloud.picon.backend.domain.request.draft;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static cloud.picon.backend.domain.request.draft.RedisRequestDraftQuota.DECREMENT_IF_POSITIVE;
import static cloud.picon.backend.domain.request.draft.RedisRequestDraftQuota.INCREMENT_WITH_EXPIRY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class RedisRequestDraftQuotaTest {

    private final StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
    private final RedisRequestDraftQuota quota = new RedisRequestDraftQuota(redisTemplate);
    private final List<String> keys = List.of("request-draft:7:" + LocalDate.now(ZoneId.of("Asia/Seoul")));

    @Test
    void countsWithTwoDayExpiryInOneScript() {
        when(redisTemplate.execute(INCREMENT_WITH_EXPIRY, keys, "172800")).thenReturn(1L);

        assertThat(quota.tryAcquire(7, 20)).isTrue();
        verify(redisTemplate).execute(INCREMENT_WITH_EXPIRY, keys, "172800");
        assertThat(INCREMENT_WITH_EXPIRY.getScriptAsString()).contains("INCR", "TTL", "EXPIRE");
    }

    @Test
    void allowsUpToTheLimit() {
        when(redisTemplate.execute(INCREMENT_WITH_EXPIRY, keys, "172800")).thenReturn(20L);

        assertThat(quota.tryAcquire(7, 20)).isTrue();
    }

    @Test
    void rejectsAfterTheLimit() {
        when(redisTemplate.execute(INCREMENT_WITH_EXPIRY, keys, "172800")).thenReturn(21L);

        assertThat(quota.tryAcquire(7, 20)).isFalse();
    }

    @Test
    void releaseDecrementsOnlyPositiveCountOfToday() {
        quota.release(7);

        verify(redisTemplate).execute(DECREMENT_IF_POSITIVE, keys);
        assertThat(DECREMENT_IF_POSITIVE.getScriptAsString()).contains("count > 0", "DECR");
    }

    @Test
    void failsWhenRedisReturnsNoCount() {
        when(redisTemplate.execute(INCREMENT_WITH_EXPIRY, keys, "172800")).thenReturn(null);

        assertThatThrownBy(() -> quota.tryAcquire(7, 20)).isInstanceOf(IllegalStateException.class);
    }
}
