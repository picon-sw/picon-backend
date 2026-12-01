package cloud.picon.backend.domain.request.draft;

public interface RequestDraftQuota {

    // 오늘(한국 시간) 사용 횟수를 1 올리고, 한도 안이면 true
    boolean tryAcquire(long memberId, int dailyLimit);

    // AI 결과를 받지 못했을 때 오늘 사용 횟수를 1 되돌림
    void release(long memberId);
}
