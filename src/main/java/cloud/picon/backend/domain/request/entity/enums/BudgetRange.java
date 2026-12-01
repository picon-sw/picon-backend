package cloud.picon.backend.domain.request.entity.enums;

// 촬영 예산 구간 (request.budget_range)
public enum BudgetRange {
    UNDER_50K,        // 5만 원 이하
    FROM_50K_TO_100K, // 5~10만 원
    OVER_100K         // 10만 원 이상
}
