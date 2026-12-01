package cloud.picon.backend.domain.review.dto;

import cloud.picon.backend.global.apipayload.code.ErrorCode;
import cloud.picon.backend.global.apipayload.exception.BusinessException;

public enum ReviewSort {
    LATEST, RATING_HIGH, RATING_LOW;

    public static ReviewSort from(String value) {
        return switch (value) {
            case null -> LATEST;
            case "latest" -> LATEST;
            case "ratingHigh" -> RATING_HIGH;
            case "ratingLow" -> RATING_LOW;
            default -> throw new BusinessException(ErrorCode.INVALID_REQUEST);
        };
    }
}
