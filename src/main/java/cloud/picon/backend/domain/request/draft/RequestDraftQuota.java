package cloud.picon.backend.domain.request.draft;

public interface RequestDraftQuota {

    // 오늘(한국 시간) 사용 횟수를 1 올리고, 한도 안이면 true
    boolean tryAcquire(long memberId, int dailyLimit);
}
