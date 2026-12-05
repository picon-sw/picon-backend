package cloud.picon.backend.domain.request.dto;

import cloud.picon.backend.domain.request.entity.enums.RequestServiceType;
import cloud.picon.backend.domain.request.entity.enums.RequestStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;

public record MyRequestPageResponse(
        List<Item> content, int page, int size,
        @Schema(description = "현재 요청의 status 조건을 만족하는 전체 의뢰 건수") long totalElements,
        long totalPages, boolean last,
        @Schema(description = "로그인 회원의 진행 중 의뢰 전체 건수. status, page, size에 독립적")
        long inProgressCount,
        @Schema(description = "로그인 회원의 완료 의뢰 전체 건수. status, page, size에 독립적")
        long completedCount
) {
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Item(
            long requestId, String title, RequestServiceType serviceType,
            @Schema(description = "저장된 RequestStatus") RequestStatus status,
            @Schema(description = "조회 시 계산하는 화면 표시용 상태",
                    allowableValues = {"WAITING_FOR_PROPOSAL", "PROPOSAL_RECEIVED", "RESERVATION_CONFIRMED",
                            "RESERVATION_IN_PROGRESS", "COMPLETED", "CANCELLED", "UNKNOWN"})
            String displayStatus,
            long proposalCount, String preferredDate, String preferredTime,
            String region, String locationDetail, Integer peopleCount,
            @Schema(description = "MVP에서는 항상 명시적 null", nullable = true, types = {"string", "null"})
            String selectionDeadline,
            ReservationSummary reservation,
            @Schema(description = "의뢰 생성 시각 (UTC)", example = "2026-12-05T10:00:00Z")
            OffsetDateTime createdAt
    ) {}

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record ReservationSummary(
            long reservationId, String reservationStatus, long expertId, String expertNickname,
            String reservationDate, String reservationTime
    ) {}
}
