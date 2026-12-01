package cloud.picon.backend.domain.request.entity.enums;

import cloud.picon.backend.domain.expert.entity.Specialty;

// 요청서 서비스 유형 (request.service_type)
public enum RequestServiceType {
    SHOOTING, // 촬영
    EDITING;  // 보정

    // 요청을 받을 전문가가 제공해야 하는 분야
    public Specialty specialty() {
        return Specialty.valueOf(name());
    }
}
