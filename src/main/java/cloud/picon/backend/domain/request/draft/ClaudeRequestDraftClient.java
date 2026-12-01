package cloud.picon.backend.domain.request.draft;

import cloud.picon.backend.domain.mood.Mood;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.SocketTimeoutException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static cloud.picon.backend.domain.request.draft.RequestDraftException.Kind.*;

// 호출 방식은 AI 리뷰 요약의 ClaudeReviewSummaryClient와 같고, 사진 1장과 서비스 유형을 함께 보냄
public class ClaudeRequestDraftClient {

    private static final Map<String, Object> NULLABLE_STRING =
            Map.of("anyOf", List.of(Map.of("type", "string"), Map.of("type", "null")));

    private static final Map<String, Object> OUTPUT_SCHEMA = Map.of(
            "type", "object",
            "properties", Map.of(
                    "valid", Map.of("type", "boolean"),
                    "category_group", NULLABLE_STRING,
                    "category_type", NULLABLE_STRING,
                    "category", NULLABLE_STRING,
                    "mood", Map.of("type", "array", "items", Map.of("type", "string",
                            "enum", Arrays.stream(Mood.values()).map(Mood::getLabel).toList())),
                    "request_text", Map.of("type", "string")),
            "required", List.of("valid", "category_group", "category_type", "category", "mood", "request_text"),
            "additionalProperties", false);

    private final RestClient client;
    private final ClaudeRequestDraftProperties properties;

    public ClaudeRequestDraftClient(RestClient client, ClaudeRequestDraftProperties properties) {
        this.client = client;
        this.properties = properties;
    }

    // jpegBase64: 크기를 줄인 JPEG 사진을 base64로 인코딩한 값
    public String draft(String prompt, String serviceType, String jpegBase64) {
        if (!StringUtils.hasText(properties.apiKey())) {
            throw new RequestDraftException(CONFIGURATION, "ANTHROPIC_API_KEY is required for request drafts");
        }

        var image = Map.of("type", "image", "source",
                Map.of("type", "base64", "media_type", "image/jpeg", "data", jpegBase64));
        var text = Map.of("type", "text", "text", "service_type: " + serviceType);
        var request = Map.of(
                "model", properties.model(),
                "max_tokens", properties.maxTokens(),
                "thinking", Map.of("type", "disabled"),
                "system", prompt,
                "messages", List.of(Map.of("role", "user", "content", List.of(image, text))),
                "output_config", Map.of("format", Map.of("type", "json_schema", "schema", OUTPUT_SCHEMA)));

        try {
            return client.post()
                    .uri("/v1/messages")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Authorization", "Bearer " + properties.apiKey())
                    .header("anthropic-version", properties.apiVersion())
                    .body(request)
                    .retrieve()
                    .onStatus(status -> !status.is2xxSuccessful(),
                            (sent, response) -> { throw httpError(response.getStatusCode().value()); })
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw httpError(e.getStatusCode().value());
        } catch (ResourceAccessException e) {
            for (Throwable cause = e.getCause(); cause != null; cause = cause.getCause()) {
                if (cause instanceof SocketTimeoutException) {
                    throw new RequestDraftException(TIMEOUT, "Claude request timed out");
                }
            }
            throw new RequestDraftException(TRANSPORT, "Claude communication failed");
        } catch (RestClientException e) {
            throw new RequestDraftException(INVALID_RESPONSE, "Claude response could not be read");
        }
    }

    private RequestDraftException httpError(int status) {
        var kind = switch (status) {
            case 401, 403 -> AUTHENTICATION;
            case 429 -> RATE_LIMIT;
            default -> status >= 500 ? PROVIDER : HTTP;
        };
        return new RequestDraftException(kind, "Claude returned HTTP " + status);
    }
}
