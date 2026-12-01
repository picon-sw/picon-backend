package cloud.picon.backend.domain.edititem;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 보정 항목. 요청서(request_edit_item)와 전문가(expert_edit_item)가 같은 값을 써서 추천 때 비교함
@Getter
@RequiredArgsConstructor
public enum EditItem {
    SKIN("피부·잡티"),
    COLOR("색감"),
    FACE_TYPE("얼굴형"),
    BODY_TYPE("체형"),
    BACKGROUND("배경 정리·합성"),
    RESTORE("복원");

    private final String label;
}
