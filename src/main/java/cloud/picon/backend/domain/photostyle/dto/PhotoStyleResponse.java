package cloud.picon.backend.domain.photostyle.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

public record PhotoStyleResponse(
        Long photoStyleId,
        String name,
        @JsonInclude(JsonInclude.Include.ALWAYS)
        @Schema(nullable = true, types = {"integer", "null"}, format = "int64")
        Long upperPhotoStyleId
) {
}
