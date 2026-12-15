package cloud.picon.backend.domain.member.dto;

import cloud.picon.backend.domain.member.entity.ServiceType;
import cloud.picon.backend.domain.mood.Mood;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.UniqueElements;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.util.StdConverter;

import java.util.List;

@Schema(example = """
        {"serviceType":"SHOOTING_EDITING","moods":["BRIGHT","NATURAL","CALM"]}
        """)
public record MemberPreferenceRequest(
        @NotNull(message = "필요한 도움을 선택해 주세요.")
        @Schema(example = "SHOOTING_EDITING", requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonDeserialize(converter = ServiceTypeName.class)
        ServiceType serviceType,

        @NotNull(message = "좋아하는 사진 분위기를 선택해 주세요.")
        @Size(min = 1, max = 3, message = "사진 분위기는 1~3개 선택해 주세요.")
        @UniqueElements(message = "사진 분위기는 중복 없이 선택해 주세요.")
        @ArraySchema(minItems = 1, maxItems = 3, uniqueItems = true, schema = @Schema(implementation = Mood.class))
        @JsonDeserialize(contentConverter = MoodName.class)
        List<@NotNull(message = "사진 분위기 값이 비어 있습니다.") Mood> moods
) {
    // Jackson 기본 설정에서 허용하는 숫자 인덱스 대신 정확한 Enum 이름만 받는다.
    static class ServiceTypeName extends StdConverter<String, ServiceType> {
        @Override
        public ServiceType convert(String value) {
            return ServiceType.valueOf(value);
        }
    }

    static class MoodName extends StdConverter<String, Mood> {
        @Override
        public Mood convert(String value) {
            return Mood.valueOf(value);
        }
    }
}
