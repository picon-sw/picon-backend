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

    private final StringRedisTemplate redisTemplate;

    @Override
    public boolean tryAcquire(long memberId, int dailyLimit) {
        String key = "request-draft:" + memberId + ":" + LocalDate.now(KOREA);
        Long count = redisTemplate.execute(INCREMENT_WITH_EXPIRY, List.of(key),
                String.valueOf(EXPIRY.toSeconds()));
        if (count == null) {
            throw new IllegalStateException("Unable to count request drafts");
        }
        return count <= dailyLimit;
    }
}