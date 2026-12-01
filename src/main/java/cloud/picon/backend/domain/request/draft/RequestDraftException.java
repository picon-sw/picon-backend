package cloud.picon.backend.domain.request.draft;

// AI 리뷰 요약의 ReviewSummaryException과 같은 분류
public final class RequestDraftException extends RuntimeException {

    public enum Kind {
        CONFIGURATION, AUTHENTICATION, RATE_LIMIT, PROVIDER, HTTP, TIMEOUT, TRANSPORT, INVALID_RESPONSE
    }

    private final Kind kind;

    public RequestDraftException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
