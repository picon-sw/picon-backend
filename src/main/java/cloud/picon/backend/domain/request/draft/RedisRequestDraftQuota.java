package cloud.picon.backend.domain.request.draft;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;

@Component
@RequiredArgsConstructor
public class RedisRequestDraftQuota implements RequestDraftQuota {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    private final StringRedisTemplate redisTemplate;

    @Override
    public boolean tryAcquire(long memberId, int dailyLimit) {
        String key = "request-draft:" + memberId + ":" + LocalDate.now(KOREA);
        Long count = redisTemplate.opsForValue().increment(key);
        if (count == null) {
            throw new IllegalStateException("Unable to count request drafts");
        }
        if (count == 1) {
            // 날짜가 바뀐 뒤 남는 키는 이틀 뒤 자동 삭제
            redisTemplate.expire(key, Duration.ofDays(2));
        }
        return count <= dailyLimit;
    }
}
