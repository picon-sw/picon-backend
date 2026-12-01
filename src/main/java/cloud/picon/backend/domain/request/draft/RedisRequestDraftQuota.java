package cloud.picon.backend.domain.request.draft;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class RedisRequestDraftQuota implements RequestDraftQuota {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    // 날짜가 바뀐 뒤 남는 키는 이틀 뒤 자동 삭제
    private static final Duration EXPIRY = Duration.ofDays(2);
    // 한도 확인, 횟수 증가, 만료 설정을 Redis 안에서 한 번에 처리
    // 한도에 도달했으면 횟수를 올리지 않고 -1. 만료가 없는 키는 다음 호출 때 다시 설정
    static final RedisScript<Long> ACQUIRE = RedisScript.of("""
            local count = tonumber(redis.call('GET', KEYS[1]) or '0')
            if count >= tonumber(ARGV[2]) then
                return -1
            end
            count = redis.call('INCR', KEYS[1])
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
    public Optional<Ticket> tryAcquire(long memberId, int dailyLimit) {
        String key = "request-draft:" + memberId + ":" + LocalDate.now(KOREA);
        Long count = redisTemplate.execute(ACQUIRE, List.of(key),
                String.valueOf(EXPIRY.toSeconds()), String.valueOf(dailyLimit));
        if (count == null) {
            throw new IllegalStateException("Unable to count request drafts");
        }
        return count < 0 ? Optional.empty() : Optional.of(new Ticket(key));
    }

    @Override
    public void release(Ticket ticket) {
        redisTemplate.execute(DECREMENT_IF_POSITIVE, List.of(ticket.key()));
    }
}