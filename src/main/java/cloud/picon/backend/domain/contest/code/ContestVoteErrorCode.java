package cloud.picon.backend.domain.contest.code;

import cloud.picon.backend.global.apipayload.code.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ContestVoteErrorCode implements BaseErrorCode {
    ENTRY_NOT_FOUND(HttpStatus.NOT_FOUND, "ENTRY_NOT_FOUND", "출품작을 찾을 수 없습니다."),
    VOTE_NOT_ALLOWED(HttpStatus.FORBIDDEN, "VOTE_NOT_ALLOWED", "투표할 수 없습니다."),
    ALREADY_VOTED(HttpStatus.CONFLICT, "ALREADY_VOTED", "이미 투표한 출품작입니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
