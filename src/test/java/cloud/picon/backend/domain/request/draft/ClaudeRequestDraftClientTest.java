package cloud.picon.backend.domain.request.draft;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.time.Duration;

import static cloud.picon.backend.domain.request.draft.RequestDraftException.Kind.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ClaudeRequestDraftClientTest {

    private static final String BASE_URL = "https://claude.example.invalid";
    private static final String PROMPT = "요청서 초안을 만들어 주세요.";
    private MockRestServiceServer server;
    private ClaudeRequestDraftClient client;

    @BeforeEach
    void setUp() {
        client = clientWithKey("mock-key");
    }

    @Test
    void sendsImageAndServiceTypeWithOutputSchema() {
        server.expect(once(), requestTo(BASE_URL + "/v1/messages"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer mock-key"))
                .andExpect(header("anthropic-version", "2026-10-21"))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.model").value("claude-haiku-5-5"))
                .andExpect(jsonPath("$.max_tokens").value(512))
                .andExpect(jsonPath("$.thinking.type").value("disabled"))
                .andExpect(jsonPath("$.system").value(PROMPT))
                .andExpect(jsonPath("$.messages.length()").value(1))
                .andExpect(jsonPath("$.messages[0].role").value("user"))
                .andExpect(jsonPath("$.messages[0].content[0].type").value("image"))
                .andExpect(jsonPath("$.messages[0].content[0].source.type").value("base64"))
                .andExpect(jsonPath("$.messages[0].content[0].source.media_type").value("image/jpeg"))
                .andExpect(jsonPath("$.messages[0].content[0].source.data").value("AAEC"))
                .andExpect(jsonPath("$.messages[0].content[1].text").value("service_type: SHOOTING"))
                .andExpect(jsonPath("$.output_config.format.type").value("json_schema"))
                .andExpect(jsonPath("$.output_config.format.schema.additionalProperties").value(false))
                .andExpect(jsonPath("$.output_config.format.schema.required").value(
                        hasItems("valid", "category_group", "category_type", "category", "mood", "request_text")))
                .andExpect(jsonPath("$.output_config.format.schema.properties.mood.items.enum").value(
                        hasItems("밝음", "자연스러움", "차분함", "세련됨", "몽환적", "개성적", "극적 표현")))
                .andRespond(withSuccess("{\"stop_reason\":\"end_turn\"}", MediaType.APPLICATION_JSON));

        assertThat(client.draft(PROMPT, "SHOOTING", "AAEC")).isEqualTo("{\"stop_reason\":\"end_turn\"}");
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 401, 403, 413, 429, 500, 529})
    void classifiesHttpErrors(int status) {
        server.expect(once(), requestTo(BASE_URL + "/v1/messages"))
                .andRespond(withStatus(HttpStatusCode.valueOf(status)).body("sensitive upstream body"));
        var expected = switch (status) {
            case 401, 403 -> AUTHENTICATION;
            case 429 -> RATE_LIMIT;
            case 500, 529 -> PROVIDER;
            default -> HTTP;
        };
        assertFailure(expected);
    }

    @Test
    void classifiesTimeout() {
        server.expect(once(), requestTo(BASE_URL + "/v1/messages"))
                .andRespond(withException(new SocketTimeoutException("mock")));
        assertFailure(TIMEOUT);
    }

    @Test
    void classifiesCommunicationFailure() {
        server.expect(once(), requestTo(BASE_URL + "/v1/messages"))
                .andRespond(withException(new IOException("mock")));
        assertFailure(TRANSPORT);
    }

    @Test
    void rejectsMissingKeyBeforeSending() {
        client = clientWithKey("");
        assertFailure(CONFIGURATION);
    }

    private void assertFailure(RequestDraftException.Kind kind) {
        assertThatThrownBy(() -> client.draft(PROMPT, "SHOOTING", "AAEC"))
                .isInstanceOfSatisfying(RequestDraftException.class, exception -> {
                    assertThat(exception.kind()).isEqualTo(kind);
                    assertThat(exception.getMessage()).doesNotContain("mock-key", "sensitive upstream body");
                    assertThat(exception.getCause()).isNull();
                });
        server.verify();
    }

    private ClaudeRequestDraftClient clientWithKey(String key) {
        var properties = new ClaudeRequestDraftProperties(URI.create(BASE_URL), key, "claude-haiku-5-5",
                "2026-10-21", 512, Duration.ofSeconds(3), Duration.ofSeconds(30), null, 20, 1568);
        var builder = RestClient.builder().baseUrl(BASE_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        return new ClaudeRequestDraftClient(builder.build(), properties);
    }
}
