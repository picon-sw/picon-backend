package cloud.picon.backend.domain.request.entity.enums;

// 요청을 받은 전문가의 응답 상태 (request_recipient.status)
public enum RecipientStatus {
    PENDING,   // 대기
    RESPONDED, // 제안 완료
    DECLINED   // 거절
}
