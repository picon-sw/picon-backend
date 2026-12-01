package cloud.picon.backend.domain.request;

import cloud.picon.backend.domain.request.draft.ClaudeRequestDraftClient;
import cloud.picon.backend.domain.request.draft.RequestDraftException;
import cloud.picon.backend.domain.request.draft.RequestDraftQuota;
import cloud.picon.backend.global.jwt.JwtProvider;
import cloud.picon.backend.global.s3.S3ObjectReader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RequestDraftIntegrationTest {

    private static final String PATH = "/api/requests/drafts";
    // 다른 테스트의 회원 ID와 겹치지 않게 큰 값 사용
    private static final long MEMBER = 9007;
    private static final String KEY = "requests/9007/123e4567-e89b-12d3-a456-426614174000.jpg";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final RequestDraftQuota.Ticket TICKET = new RequestDraftQuota.Ticket("request-draft:9007:test");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtProvider jwtProvider;
    @MockitoBean S3ObjectReader objectReader;
    @MockitoBean RequestDraftQuota quota;
    @MockitoBean ClaudeRequestDraftClient client;

    private String authorization;

    @BeforeEach
    void setUp() throws IOException {
        cleanUp();
        insertMember(MEMBER, true);
        // 다른 테스트의 사진 스타일과 겹치지 않는 ID로 일부 계층만 넣음
        insertStyle(901, "인물", null);
        insertStyle(911, "프로필·증명", 901L);
        insertStyle(91101, "프로필", 911L);
        insertStyle(913, "관계", 901L);
        insertStyle(902, "반려동물", null);
        insertStyle(921, "기념", 902L);
        insertStyle(92101, "생일", 921L);
        when(objectReader.read(eq(KEY), anyLong())).thenReturn(Optional.of(jpeg(400, 300)));
        when(quota.tryAcquire(anyLong(), anyInt())).thenReturn(Optional.of(TICKET));
        authorization = "Bearer " + jwtProvider.createAccessToken(MEMBER);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM member WHERE member_id = ?", MEMBER);
        jdbc.update("DELETE FROM photo_style WHERE photo_style_id IN (91101, 92101)");
        jdbc.update("DELETE FROM photo_style WHERE photo_style_id IN (911, 913, 921)");
        jdbc.update("DELETE FROM photo_style WHERE photo_style_id IN (901, 902)");
    }

    // onboarded가 true면 온보딩과 같이 약관·개인정보 동의 일시까지 기록
    private void insertMember(long id, boolean onboarded) {
        String agreedAt = onboarded ? "CURRENT_TIMESTAMP" : "NULL";
        jdbc.update("INSERT INTO member(member_id, nickname, terms_agreed_at, privacy_agreed_at, onboarded_at, "
                + "created_at, updated_at) VALUES (?, '의뢰인', " + agreedAt + ", " + agreedAt + ", " + agreedAt
                + ", CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", id);
    }

    private void insertStyle(long id, String name, Long upperId) {
        jdbc.update("INSERT INTO photo_style(photo_style_id, name, upper_photo_style_id) VALUES (?, ?, ?)",
                id, name, upperId);
    }

    private static byte[] jpeg(int width, int height) throws IOException {
        var output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "jpg", output);
        return output.toByteArray();
    }

    // Claude Messages API 응답 형태로 감쌈
    private static String message(String stopReason, String text) {
        return JSON.writeValueAsString(Map.of("stop_reason", stopReason,
                "content", List.of(Map.of("type", "text", "text", text))));
    }

    private ResultActions request(String serviceType, String key) throws Exception {
        return mvc.perform(post(PATH).header("Authorization", authorization).contentType(MediaType.APPLICATION_JSON)
                .content("{\"serviceType\":\"" + serviceType + "\",\"imageKey\":\"" + key + "\"}"));
    }

    @Test
    void mapsAiResultToStyleIdsMoodsAndText() throws Exception {
        when(client.draft(anyString(), anyString(), anyString())).thenReturn(message("end_turn", """
                {"valid":true,"category_group":"인물","category_type":"프로필·증명","category":"프로필",
                 "mood":["밝음","자연스러움","밝음","없는분위기"],"request_text":" 자연광 아래에서 편안하게 찍고 싶어요. "}"""));

        request("SHOOTING", KEY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.result.valid").value(true))
                .andExpect(jsonPath("$.result.categoryGroupId").value(901))
                .andExpect(jsonPath("$.result.categoryTypeId").value(911))
                .andExpect(jsonPath("$.result.categoryId").value(91101))
                .andExpect(jsonPath("$.result.moods").value(contains("BRIGHT", "NATURAL")))
                .andExpect(jsonPath("$.result.requestText").value("자연광 아래에서 편안하게 찍고 싶어요."));
        verify(quota, never()).release(any());

        var image = ArgumentCaptor.forClass(String.class);
        verify(client).draft(ArgumentMatchers.contains("요청서 자동 채우기"), eq("SHOOTING"), image.capture());
        byte[] sent = Base64.getDecoder().decode(image.getValue());
        assertThat(sent[0]).isEqualTo((byte) 0xFF);
        assertThat(sent[1]).isEqualTo((byte) 0xD8);
        verify(quota).tryAcquire(MEMBER, 20);
    }

    @Test
    void dailyLimitIsNotReleased() throws Exception {
        when(quota.tryAcquire(anyLong(), anyInt())).thenReturn(Optional.empty());

        request("SHOOTING", KEY).andExpect(status().isTooManyRequests());
        verify(quota, never()).release(any());
    }

    @Test
    void dropsLevelsThatDoNotFollowTheHierarchy() throws Exception {
        // 인물 아래에 '기념'은 없음(반려동물 아래에만 있음) → 중분류부터 null
        when(client.draft(anyString(), anyString(), anyString())).thenReturn(message("end_turn", """
                {"valid":true,"category_group":"인물","category_type":"기념","category":"생일","mood":[],"request_text":""}"""));

        request("SHOOTING", KEY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.valid").value(true))
                .andExpect(jsonPath("$.result.categoryGroupId").value(901))
                .andExpect(jsonPath("$.result.categoryTypeId").value(nullValue()))
                .andExpect(jsonPath("$.result.categoryId").value(nullValue()));
    }

    @Test
    void editingKeepsOnlyRequestText() throws Exception {
        // AI가 보정 요청에 스타일·분위기를 채워도 서버는 요청 사항만 내려줌
        when(client.draft(anyString(), anyString(), anyString())).thenReturn(message("end_turn", """
                {"valid":true,"category_group":"인물","category_type":"프로필·증명","category":"프로필",
                 "mood":["밝음"],"request_text":"밝고 부드러운 톤으로 보정해 주세요."}"""));

        request("EDITING", KEY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.valid").value(true))
                .andExpect(jsonPath("$.result.categoryGroupId").value(nullValue()))
                .andExpect(jsonPath("$.result.categoryTypeId").value(nullValue()))
                .andExpect(jsonPath("$.result.categoryId").value(nullValue()))
                .andExpect(jsonPath("$.result.moods").value(empty()))
                .andExpect(jsonPath("$.result.requestText").value("밝고 부드러운 톤으로 보정해 주세요."));
        verify(client).draft(anyString(), eq("EDITING"), anyString());
    }

    @Test
    void unknownGroupBecomesNull() throws Exception {
        when(client.draft(anyString(), anyString(), anyString())).thenReturn(message("end_turn", """
                {"valid":true,"category_group":"없는분류","category_type":"프로필·증명","category":"프로필",
                 "mood":[],"request_text":""}"""));

        request("SHOOTING", KEY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.categoryGroupId").value(nullValue()))
                .andExpect(jsonPath("$.result.categoryTypeId").value(nullValue()))
                .andExpect(jsonPath("$.result.categoryId").value(nullValue()));
    }

    @Test
    void tooLongRequestTextBecomesEmpty() throws Exception {
        String longText = "가".repeat(101);
        when(client.draft(anyString(), anyString(), anyString())).thenReturn(message("end_turn",
                "{\"valid\":true,\"category_group\":null,\"category_type\":null,\"category\":null,\"mood\":[],"
                        + "\"request_text\":\"" + longText + "\"}"));

        request("SHOOTING", KEY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.requestText").value(""));
    }

    @Test
    void invalidPhotoReturnsDefaults() throws Exception {
        when(client.draft(anyString(), anyString(), anyString())).thenReturn(message("end_turn", """
                {"valid":false,"category_group":null,"category_type":null,"category":null,"mood":[],"request_text":""}"""));

        request("SHOOTING", KEY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.valid").value(false))
                .andExpect(jsonPath("$.result.categoryGroupId").value(nullValue()))
                .andExpect(jsonPath("$.result.moods").value(empty()))
                .andExpect(jsonPath("$.result.requestText").value(""));
    }

    @Test
    void refusalIsTreatedAsInvalidPhoto() throws Exception {
        when(client.draft(anyString(), anyString(), anyString())).thenReturn(message("refusal", ""));

        request("SHOOTING", KEY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.valid").value(false));
        // AI가 판단한 결과라 횟수는 그대로 사용
        verify(quota, never()).release(any());
    }

    @Test
    void unreadableFileSkipsAi() throws Exception {
        when(objectReader.read(eq(KEY), anyLong())).thenReturn(Optional.of("not an image".getBytes()));

        request("SHOOTING", KEY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.valid").value(false));
        verifyNoInteractions(client);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "requests/9008/123e4567-e89b-12d3-a456-426614174000.jpg",
            "requests/9007/../9008/123e4567-e89b-12d3-a456-426614174000.jpg",
            "requests/9007/photo.jpg",
            "portfolio/123e4567-e89b-12d3-a456-426614174000.jpg",
            "requests/9007/123e4567-e89b-12d3-a456-426614174000.gif"
    })
    void rejectsKeysNotIssuedToTheMember(String key) throws Exception {
        request("SHOOTING", key)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(objectReader, quota, client);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"serviceType\":\"SHOOTING\"}",
            "{\"imageKey\":\"requests/9007/123e4567-e89b-12d3-a456-426614174000.jpg\"}",
            "{\"serviceType\":\"SHOOTING_EDITING\",\"imageKey\":\"requests/9007/123e4567-e89b-12d3-a456-426614174000.jpg\"}",
            "{\"serviceType\":\"shooting\",\"imageKey\":\"requests/9007/123e4567-e89b-12d3-a456-426614174000.jpg\"}",
            "{\"serviceType\":\"SHOOTING\",\"imageKey\":\" \"}"
    })
    void rejectsInvalidBodies(String body) throws Exception {
        mvc.perform(post(PATH).header("Authorization", authorization).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(objectReader, quota, client);
    }

    @Test
    void missingUploadIsNotFoundAndNotCounted() throws Exception {
        when(objectReader.read(eq(KEY), anyLong())).thenReturn(Optional.empty());

        request("SHOOTING", KEY)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
        verifyNoInteractions(quota, client);
    }

    @Test
    void dailyLimitStopsBeforeAi() throws Exception {
        when(quota.tryAcquire(anyLong(), anyInt())).thenReturn(Optional.empty());

        request("SHOOTING", KEY)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"));
        verifyNoInteractions(client);
    }

    @Test
    void aiFailureIsBadGateway() throws Exception {
        when(client.draft(anyString(), anyString(), anyString()))
                .thenThrow(new RequestDraftException(RequestDraftException.Kind.PROVIDER, "Claude returned HTTP 500"));

        request("SHOOTING", KEY)
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("AI_SERVER_ERROR"));
        verify(quota).release(TICKET);
    }

    @Test
    void aiFailureStillRespondsWhenReleaseFails() throws Exception {
        when(client.draft(anyString(), anyString(), anyString()))
                .thenThrow(new RequestDraftException(RequestDraftException.Kind.TIMEOUT, "Claude request timed out"));
        doThrow(new IllegalStateException("redis down")).when(quota).release(TICKET);

        request("SHOOTING", KEY)
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("AI_SERVER_ERROR"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"not json", "{\"stop_reason\":\"max_tokens\",\"content\":[]}"})
    void unreadableAiResponseIsBadGateway(String response) throws Exception {
        when(client.draft(anyString(), anyString(), anyString())).thenReturn(response);

        request("SHOOTING", KEY)
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("AI_SERVER_ERROR"));
        verify(quota).release(TICKET);
    }

    @Test
    void aiResultWithoutValidFlagIsBadGateway() throws Exception {
        when(client.draft(anyString(), anyString(), anyString())).thenReturn(message("end_turn", "{}"));

        request("SHOOTING", KEY)
                .andExpect(status().isBadGateway());
    }

    @Test
    void requiresOnboardingBeforeSendingPhoto() throws Exception {
        jdbc.update("DELETE FROM member WHERE member_id = ?", MEMBER);
        insertMember(MEMBER, false);

        request("SHOOTING", KEY)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ONBOARDING_REQUIRED"));
        verifyNoInteractions(objectReader, quota, client);
    }

    @Test
    void missingMemberMustLogInAgain() throws Exception {
        jdbc.update("DELETE FROM member WHERE member_id = ?", MEMBER);

        request("SHOOTING", KEY)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        verifyNoInteractions(objectReader, quota, client);
    }

    @Test
    void requiresLogin() throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serviceType\":\"SHOOTING\",\"imageKey\":\"" + KEY + "\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(objectReader, quota, client);
    }
}