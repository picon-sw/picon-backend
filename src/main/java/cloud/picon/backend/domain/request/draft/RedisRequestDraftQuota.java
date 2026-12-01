package cloud.picon.backend.domain.request.draft;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Component
@RequiredArgsConstructor
public class RedisRequestDraftQuota implements RequestDraftQuota {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    // 날짜가 바뀐 뒤 남는 키는 이틀 뒤 자동 삭제
    private static final Duration EXPIRY = Duration.ofDays(2);
    // 횟수 증가와 만료 설정을 Redis 안에서 한 번에 처리. 만료가 없는 키는 다음 호출 때 다시 설정
    static final RedisScript<Long> INCREMENT_WITH_EXPIRY = RedisScript.of("""
            local count = redis.call('INCR', KEYS[1])
            if redis.call('TTL', KEYS[1]) == -1 then
                redis.call('EXPIRE', KEYS[1], ARGV[1])
            end
            return count
            """, Long.class);
    // 키가 있고 1 이상일 때만 줄여서 음수나 만료 없는 키가 생기지 않게 함
    static final RedisScript<Long> DECREMENT_IF_POSITIVE = RedisScript.of("""
            local count = tonumber(redis.call('GET', KEYS[1]) or '0')
            if count > 0 then
                return redis.call('DECR', KEYS[1])
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redisTemplate;

    @Override
    public boolean tryAcquire(long memberId, int dailyLimit) {
        Long count = redisTemplate.execute(INCREMENT_WITH_EXPIRY, List.of(key(memberId)),
                String.valueOf(EXPIRY.toSeconds()));
        if (count == null) {
            throw new IllegalStateException("Unable to count request drafts");
        }
        return count <= dailyLimit;
    }

    @Override
    public void release(long memberId) {
        redisTemplate.execute(DECREMENT_IF_POSITIVE, List.of(key(memberId)));
    }

    private static String key(long memberId) {
        return "request-draft:" + memberId + ":" + LocalDate.now(KOREA);
    }
}
