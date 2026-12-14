package cloud.picon.backend.domain.contest.code;

import cloud.picon.backend.global.apipayload.code.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ContestErrorCode implements BaseErrorCode {

    CONTEST_NOT_FOUND(HttpStatus.NOT_FOUND, "CONTEST_NOT_FOUND", "콘테스트를 찾을 수 없습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
