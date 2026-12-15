package cloud.picon.backend.domain.member.dto;

import cloud.picon.backend.global.s3.ImageUploadPolicy;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

public record ProfileImageUploadUrlRequest(
        @Schema(allowableValues = {"image/jpeg", "image/png", "image/webp"})
        @NotNull String contentType,

        @Schema(description = "파일 크기(바이트)", example = "524288")
        @JsonDeserialize(using = FileSizeDeserializer.class)
        @NotNull @Min(1) @Max(ImageUploadPolicy.MAX_BYTES) Long size) {

    // 문자열이나 소수가 서명할 정수 바이트 수로 자동 변환되지 않도록 한다.
    static class FileSizeDeserializer extends ValueDeserializer<Long> {
        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                return context.reportInputMismatch(Long.class, "Expected an integer file size");
            }
            return parser.getLongValue();
        }
    }
}
