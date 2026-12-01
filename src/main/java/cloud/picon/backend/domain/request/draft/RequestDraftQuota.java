package cloud.picon.backend.domain.request.draft;

import java.util.Optional;

public interface RequestDraftQuota {

    // 오늘(한국 시간) 한도 안이면 횟수를 1 올리고 되돌릴 때 쓸 표를 돌려줌. 한도를 넘으면 빈 값이고 횟수는 그대로
    Optional<Ticket> tryAcquire(long memberId, int dailyLimit);

    // AI 결과를 받지 못했을 때 표를 받은 날의 횟수를 1 되돌림
    void release(Ticket ticket);

    // 횟수를 올린 날짜의 카운터 키. 자정을 넘겨 실패해도 원래 날짜에서 되돌리기 위해 보관
    record Ticket(String key) {
    }
}