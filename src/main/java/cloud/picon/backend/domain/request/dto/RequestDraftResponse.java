package cloud.picon.backend.domain.request.dto;

import cloud.picon.backend.domain.mood.Mood;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

// 값이 없는 칸도 null로 내려줌 (프론트가 칸을 비우는 기준)
@JsonInclude(JsonInclude.Include.ALWAYS)
public record RequestDraftResponse(
        boolean valid,
        @Schema(nullable = true, types = {"integer", "null"}) Long categoryGroupId,
        @Schema(nullable = true, types = {"integer", "null"}) Long categoryTypeId,
        @Schema(nullable = true, types = {"integer", "null"}) Long categoryId,
        List<Mood> moods,
        String requestText) {

    public static RequestDraftResponse invalid() {
        return new RequestDraftResponse(false, null, null, null, List.of(), "");
    }
}
