package cloud.picon.backend.domain.request.service;

import cloud.picon.backend.domain.member.entity.Member;
import cloud.picon.backend.domain.member.repository.MemberRepository;
import cloud.picon.backend.domain.mood.Mood;
import cloud.picon.backend.domain.photostyle.repository.PhotoStyleQueryRepository;
import cloud.picon.backend.domain.request.code.RequestErrorCode;
import cloud.picon.backend.domain.request.draft.ClaudeRequestDraftClient;
import cloud.picon.backend.domain.request.draft.ClaudeRequestDraftProperties;
import cloud.picon.backend.domain.request.draft.ReferenceImageResizer;
import cloud.picon.backend.domain.request.draft.RequestDraftException;
import cloud.picon.backend.domain.request.draft.RequestDraftQuota;
import cloud.picon.backend.domain.request.dto.RequestDraftRequest;
import cloud.picon.backend.domain.request.dto.RequestDraftResponse;
import cloud.picon.backend.global.apipayload.code.ErrorCode;
import cloud.picon.backend.global.apipayload.exception.BusinessException;
import cloud.picon.backend.global.s3.S3ObjectReader;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static tools.jackson.databind.DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY;
import static tools.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS;

@Slf4j
@Service
public class RequestDraftService {

    // 업로드 URL 발급 API의 장당 최대 크기와 같음
    private static final long MAX_IMAGE_BYTES = 10_485_760L;
    private static final int MAX_MOODS = 3;
    private static final int MAX_REQUEST_TEXT = 100;
    private static final Map<String, Mood> MOODS_BY_LABEL =
            Arrays.stream(Mood.values()).collect(Collectors.toMap(Mood::getLabel, Function.identity()));

    private final MemberRepository memberRepository;
    private final S3ObjectReader objectReader;
    private final RequestDraftQuota quota;
    private final ReferenceImageResizer resizer;
    private final ClaudeRequestDraftClient client;
    private final ClaudeRequestDraftProperties properties;
    private final PhotoStyleQueryRepository photoStyles;
    private final JsonMapper jsonMapper;

    public RequestDraftService(MemberRepository memberRepository, S3ObjectReader objectReader,
                               RequestDraftQuota quota, ReferenceImageResizer resizer,
                               ClaudeRequestDraftClient client, ClaudeRequestDraftProperties properties,
                               PhotoStyleQueryRepository photoStyles, JsonMapper jsonMapper) {
        this.memberRepository = memberRepository;
        this.objectReader = objectReader;
        this.quota = quota;
        this.resizer = resizer;
        this.client = client;
        this.properties = properties;
        this.photoStyles = photoStyles;
        this.jsonMapper = jsonMapper.rebuild().enable(FAIL_ON_READING_DUP_TREE_KEY, FAIL_ON_TRAILING_TOKENS).build();
    }

    public RequestDraftResponse draft(long memberId, RequestDraftRequest request) {
        requirePrivacyAgreement(memberId);
        if (!isOwnedImageKey(request.imageKey(), memberId)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        byte[] original = objectReader.read(request.imageKey(), MAX_IMAGE_BYTES)
                .orElseThrow(() -> new BusinessException(RequestErrorCode.IMAGE_NOT_FOUND));
        RequestDraftQuota.Ticket ticket = quota.tryAcquire(memberId, properties.dailyLimit())
                .orElseThrow(() -> new BusinessException(RequestErrorCode.TOO_MANY_REQUESTS));
        // 사진 파일로 읽을 수 없으면 AI를 부르지 않고 분석 불가로 처리
        var jpeg = resizer.toJpeg(original, properties.imageMaxEdge());
        if (jpeg.isEmpty()) {
            return RequestDraftResponse.invalid();
        }

        try {
            String response = callClaude(request.serviceType(), jpeg.get());
            return interpret(response, request.serviceType());
        } catch (RuntimeException e) {
            // AI 결과를 받지 못하면 사용자 잘못이 아니므로 횟수를 돌려줌
            releaseQuietly(ticket);
            throw e;
        }
    }

    private String callClaude(RequestDraftRequest.ServiceType serviceType, byte[] jpeg) {
        try {
            return client.draft(loadPrompt(), serviceType.name(), Base64.getEncoder().encodeToString(jpeg));
        } catch (RequestDraftException e) {
            log.warn("Request draft AI call failed: kind={}", e.kind());
            if (e.kind() == RequestDraftException.Kind.CONFIGURATION) {
                throw new IllegalStateException("Request draft is not configured");
            }
            throw new BusinessException(RequestErrorCode.AI_SERVER_ERROR);
        }
    }

    // 되돌리기가 실패해도 원래 오류를 그대로 응답
    // 되돌리기가 실패해도 원래 오류를 그대로 응답
    private void releaseQuietly(RequestDraftQuota.Ticket ticket) {
        try {
            quota.release(ticket);
        } catch (RuntimeException e) {
            log.warn("Request draft quota release failed");
        }
    }

    // 사진을 외부 AI로 보내므로 온보딩에서 개인정보 수집·이용에 동의한 회원만 허용
    private void requirePrivacyAgreement(long memberId) {
        // 토큰은 유효하지만 회원이 없으면(탈퇴 등) 다시 로그인하도록 401
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        if (!member.isOnboarded() || member.getPrivacyAgreedAt() == null) {
            throw new BusinessException(ErrorCode.ONBOARDING_REQUIRED);
        }
    }

    // 업로드 URL 발급 API가 만든 키 형식: requests/{회원 ID}/{UUID}.{확장자}
    private static boolean isOwnedImageKey(String key, long memberId) {
        return Pattern.matches("requests/" + memberId
                + "/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webp)", key);
    }

    private RequestDraftResponse interpret(String response, RequestDraftRequest.ServiceType serviceType) {
        JsonNode message = parseObject(response);
        String stopReason = textField(message, "stop_reason");
        // 정책상 분석을 거절한 사진은 분석 불가로 처리
        if ("refusal".equals(stopReason)) {
            return RequestDraftResponse.invalid();
        }
        if (!"end_turn".equals(stopReason) || !message.path("content").isArray()) {
            throw aiError();
        }
        StringBuilder output = new StringBuilder();
        for (JsonNode block : message.path("content")) {
            if ("text".equals(textField(block, "type"))) {
                String text = textField(block, "text");
                if (text == null) {
                    throw aiError();
                }
                output.append(text);
            }
        }

        JsonNode result = parseObject(output.toString());
        JsonNode valid = result.path("valid");
        if (!valid.isBoolean()) {
            throw aiError();
        }
        if (!valid.booleanValue()) {
            return RequestDraftResponse.invalid();
        }

        // 보정 요청서에는 사진 스타일과 분위기가 없어 요청 사항만 사용
        if (serviceType == RequestDraftRequest.ServiceType.EDITING) {
            return new RequestDraftResponse(true, null, null, null, List.of(),
                    requestText(textField(result, "request_text")));
        }

        // 허용값이 아니거나 계층이 맞지 않는 단계부터는 null
        var rows = photoStyles.findAll();
        Long group = PhotoStyleQueryRepository.findChild(rows, null, textField(result, "category_group")).orElse(null);
        Long type = group == null ? null
                : PhotoStyleQueryRepository.findChild(rows, group, textField(result, "category_type")).orElse(null);
        Long category = type == null ? null
                : PhotoStyleQueryRepository.findChild(rows, type, textField(result, "category")).orElse(null);

        return new RequestDraftResponse(true, group, type, category, moods(result.path("mood")),
                requestText(textField(result, "request_text")));
    }

    private static List<Mood> moods(JsonNode values) {
        Set<Mood> moods = new LinkedHashSet<>();
        if (values.isArray()) {
            for (JsonNode value : values) {
                Mood mood = value.isString() ? MOODS_BY_LABEL.get(value.stringValue()) : null;
                if (mood != null && moods.size() < MAX_MOODS) {
                    moods.add(mood);
                }
            }
        }
        return new ArrayList<>(moods);
    }

    // 100자를 넘으면 초안으로 쓰기 어려워 빈 문자열로 둠
    private static String requestText(String text) {
        if (text == null) {
            return "";
        }
        String stripped = text.strip();
        return stripped.codePointCount(0, stripped.length()) > MAX_REQUEST_TEXT ? "" : stripped;
    }

    private String loadPrompt() {
        if (properties.prompt() != null) {
            try {
                String prompt = properties.prompt().getContentAsString(StandardCharsets.UTF_8);
                if (!prompt.isBlank()) {
                    return prompt;
                }
            } catch (IOException e) {
                throw new IllegalStateException("Request draft prompt could not be read");
            }
        }
        throw new IllegalStateException("A request draft prompt is required");
    }

    private JsonNode parseObject(String json) {
        if (json != null) {
            try {
                JsonNode parsed = jsonMapper.readTree(json);
                if (parsed != null && parsed.isObject()) {
                    return parsed;
                }
            } catch (JacksonException e) {
                throw aiError();
            }
        }
        throw aiError();
    }

    private static String textField(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isString() ? value.stringValue() : null;
    }

    private static BusinessException aiError() {
        return new BusinessException(RequestErrorCode.AI_SERVER_ERROR);
    }
}

