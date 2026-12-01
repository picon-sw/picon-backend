package cloud.picon.backend.domain.request.draft;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static cloud.picon.backend.domain.request.draft.RedisRequestDraftQuota.ACQUIRE;
import static cloud.picon.backend.domain.request.draft.RedisRequestDraftQuota.DECREMENT_IF_POSITIVE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class RedisRequestDraftQuotaTest {

    private final StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
    private final RedisRequestDraftQuota quota = new RedisRequestDraftQuota(redisTemplate);
    private final String todayKey = "request-draft:7:" + LocalDate.now(ZoneId.of("Asia/Seoul"));

    @Test
    void acquiresTodayWithLimitAndTwoDayExpiryInOneScript() {
        when(redisTemplate.execute(ACQUIRE, List.of(todayKey), "172800", "20")).thenReturn(1L);

        assertThat(quota.tryAcquire(7, 20)).contains(new RequestDraftQuota.Ticket(todayKey));
        verify(redisTemplate).execute(ACQUIRE, List.of(todayKey), "172800", "20");
        // 한도 확인이 증가보다 먼저라 거절된 요청은 횟수를 올리지 않음
        String script = ACQUIRE.getScriptAsString();
        assertThat(script.indexOf("ARGV[2]")).isLessThan(script.indexOf("INCR"));
        assertThat(script).contains("TTL", "EXPIRE");
    }

    @Test
    void allowsTheLastCallOfTheDay() {
        when(redisTemplate.execute(ACQUIRE, List.of(todayKey), "172800", "20")).thenReturn(20L);

        assertThat(quota.tryAcquire(7, 20)).isPresent();
    }

    @Test
    void rejectsWithoutTicketWhenLimitReached() {
        when(redisTemplate.execute(ACQUIRE, List.of(todayKey), "172800", "20")).thenReturn(-1L);

        assertThat(quota.tryAcquire(7, 20)).isEmpty();
    }

    @Test
    void releasesTheBucketOfTheTicket() {
        // 자정을 넘겨 실패해도 표에 담긴 원래 날짜의 횟수만 되돌림
        var yesterday = new RequestDraftQuota.Ticket("request-draft:7:2026-12-01");

        quota.release(yesterday);

        verify(redisTemplate).execute(DECREMENT_IF_POSITIVE, List.of("request-draft:7:2026-12-01"));
        assertThat(DECREMENT_IF_POSITIVE.getScriptAsString()).contains("count > 0", "DECR");
    }

    @Test
    void failsWhenRedisReturnsNoCount() {
        when(redisTemplate.execute(ACQUIRE, List.of(todayKey), "172800", "20")).thenReturn(null);

        assertThatThrownBy(() -> quota.tryAcquire(7, 20)).isInstanceOf(IllegalStateException.class);
    }
}