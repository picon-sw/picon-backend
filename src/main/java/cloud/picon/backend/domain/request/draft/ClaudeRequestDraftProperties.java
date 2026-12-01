package cloud.picon.backend.domain.request.draft;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;

import java.net.URI;
import java.time.Duration;

// AI 리뷰 요약(app.claude.review-summary)과 같은 구성. API 키도 같은 ANTHROPIC_API_KEY를 씀
@ConfigurationProperties("app.claude.request-draft")
public record ClaudeRequestDraftProperties(
        URI baseUrl, String apiKey, String model, String apiVersion, int maxTokens,
        Duration connectTimeout, Duration readTimeout, Resource prompt,
        int dailyLimit, int imageMaxEdge
) {
    @Override
    public String toString() {
        return "ClaudeRequestDraftProperties";
    }
}
