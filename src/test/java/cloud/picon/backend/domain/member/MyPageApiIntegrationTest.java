package cloud.picon.backend.domain.member;

import cloud.picon.backend.domain.member.entity.ServiceType;
import cloud.picon.backend.global.jwt.JwtProvider;
import cloud.picon.backend.global.s3.S3ImageUrlProvider;
import cloud.picon.backend.global.s3.S3ObjectReader;
import cloud.picon.backend.global.s3.S3UploadUrlProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mypage-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=MEMBER",
        "springdoc.api-docs.enabled=true",
        "app.swagger.username=swagger-test",
        "app.swagger.password=swagger-test"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class MyPageApiIntegrationTest {
    private static final String PATH = "/api/members/me";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtProvider jwt;
    @Autowired JsonMapper mapper;
    @MockitoBean S3ImageUrlProvider images;

    @MockitoBean S3ObjectReader objects;
    @MockitoBean S3UploadUrlProvider uploads;

    private static final String UPLOAD = PATH + "/profile-image/upload-url";
    private static final String ONBOARD = PATH + "/onboarding";
    private static final String PHOTO = """
            {"contentType":"image/jpeg","size":524288}
            """;
    private static final String FORM = """
            {"termsAgreed":true,"privacyAgreed":true,"marketingAgreed":false,"serviceType":"SHOOTING",
             "moods":["BRIGHT","NATURAL"],"nickname":"피콘사용자"}
            """;
    private static final String KEY = "profiles/1/550e8400-e29b-41d4-a716-446655440000.jpg";

    private ResultActions upload(String body, long id) throws Exception {
        return mvc.perform(post(UPLOAD).header("Authorization", "Bearer " + jwt.createAccessToken(id))
                .contentType("application/json").content(body));
    }

    private ResultActions onboard(String body) throws Exception {
        return mvc.perform(put(ONBOARD).header("Authorization", "Bearer " + jwt.createAccessToken(1L))
                .contentType("application/json").content(body));
    }

    private String withImage(String key) {
        return FORM.replace("}", ",\"profileImageKey\":" + mapper.writeValueAsString(key) + "}");
    }

    @Test
    void storesUploadedProfileAndReturnsSignedImageOnly() throws Exception {
        when(uploads.getUploadUrl(anyString(), eq("image/jpeg"), eq(524288L)))
                .thenReturn("https://example.invalid/presigned-upload");
        var response = upload(PHOTO, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.uploadUrl").value("https://example.invalid/presigned-upload"))
                .andExpect(jsonPath("$.result.expiresIn").value(600))
                .andReturn().getResponse();
        var body = mapper.readTree(response.getContentAsByteArray());
        assertThat(body.path("isSuccess").asBoolean()).isTrue();
        assertThat(body.path("code").asText()).isEqualTo("OK");
        assertThat(body.path("message").asText()).isEqualTo("요청에 성공했습니다.");
        assertThat(body.path("result").propertyNames()).containsExactlyInAnyOrder("imageKey", "uploadUrl", "expiresIn");
        String key = body.at("/result/imageKey").asText();
        assertThat(key).matches("profiles/1/[0-9a-f-]{36}\\.jpg");
        verify(uploads).getUploadUrl(key, "image/jpeg", 524288L);
        assertThat(jdbc.queryForObject("SELECT profile_image FROM member", String.class)).isNull();

        when(objects.exists(key)).thenReturn(true);
        onboard(withImage(key)).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("""
                SELECT profile_image FROM member WHERE onboarded_at IS NOT NULL AND terms_agreed_at IS NOT NULL
                AND privacy_agreed_at IS NOT NULL AND marketing_agreed_at IS NULL
                """, String.class)).isEqualTo(key);
        when(images.getImageUrl(key)).thenReturn("https://example.invalid/signed");
        find(PATH, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.nickname").value("피콘사용자"))
                .andExpect(jsonPath("$.result.profileImage").value("https://example.invalid/signed"))
                .andExpect(jsonPath("$.result.serviceType").value("SHOOTING"))
                .andExpect(jsonPath("$.result.moods", contains("BRIGHT", "NATURAL")));
        onboard(withImage("invalid")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS"));
        upload(PHOTO, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.imageKey").value(org.hamcrest.Matchers.not(key)));
        assertThat(jdbc.queryForObject("SELECT profile_image FROM member", String.class)).isEqualTo(key);
    }

    @Test
    void allowsLegacyFormWithoutImage() throws Exception {
        onboard(FORM).andExpect(status().isOk());
        find(PATH, 1).andExpect(jsonPath("$.result.profileImage").value(nullValue()));
        verifyNoInteractions(objects, images);
    }

    @Test
    void nullDoesNotClearExistingProfile() throws Exception {
        jdbc.update("UPDATE member SET profile_image = ?", KEY);
        onboard(withImage(null)).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT profile_image FROM member", String.class)).isEqualTo(KEY);
        verifyNoInteractions(objects);
    }

    @Test
    void rejectsInvalidProfileBeforeHeadAndDistinguishesMissingFromFailure() throws Exception {
        for (String invalid : List.of("", " ", KEY.replace("/1/", "/2/"), "https://example.invalid/")) {
            onboard(withImage(invalid)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }
        verifyNoInteractions(objects);
        when(objects.exists(KEY)).thenReturn(false).thenThrow(new IllegalStateException());
        onboard(withImage(KEY)).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
        onboard(withImage(KEY)).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM member WHERE nickname IS NULL AND profile_image IS NULL
                AND onboarded_at IS NULL AND terms_agreed_at IS NULL AND privacy_agreed_at IS NULL
                AND marketing_agreed_at IS NULL AND service_type IS NULL
                """, Integer.class)).isOne();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM member_mood", Integer.class)).isZero();
    }

    @Test
    void checksImageOutsideTransactionAndSkipsHeadForCompletedMember() throws Exception {
        when(objects.exists(KEY)).thenAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return true;
        });
        onboard(withImage(KEY)).andExpect(status().isOk());
        onboard(withImage(KEY)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS"));
        verify(objects).exists(KEY);
    }

    @Test
    void completedDuringFailedHeadTakesPriorityOverImageError() throws Exception {
        when(objects.exists(KEY)).thenAnswer(invocation -> {
            jdbc.update("UPDATE member SET onboarded_at = CURRENT_TIMESTAMP WHERE member_id = 1");
            return false;
        });
        onboard(withImage(KEY)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS"));
    }

    @Test
    void concurrentOnboardingCompletesOnce() throws Exception {
        var barrier = new java.util.concurrent.CyclicBarrier(2);
        when(objects.exists(KEY)).thenAnswer(invocation -> {
            barrier.await(5, java.util.concurrent.TimeUnit.SECONDS);
            return true;
        });
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Integer> submit = () ->
                    onboard(withImage(KEY)).andReturn().getResponse().getStatus();
            var first = executor.submit(submit);
            var second = executor.submit(submit);
            assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(200, 409);
        }
        verify(objects, times(2)).exists(KEY);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM member_mood", Integer.class)).isEqualTo(2);
    }

    @Test
    void requiresExistingAuthenticatedMember() throws Exception {
        for (var request : List.of(post(UPLOAD).content(PHOTO), put(ONBOARD).content(FORM))) {
            request.contentType("application/json");
            mvc.perform(request).andExpect(status().isUnauthorized());
            mvc.perform(request.header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized());
        }
        upload(PHOTO, 999).andExpect(status().isUnauthorized());
        mvc.perform(put(ONBOARD).header("Authorization", "Bearer " + jwt.createAccessToken(999L))
                .contentType("application/json").content(withImage("invalid"))).andExpect(status().isUnauthorized());
        mvc.perform(put(ONBOARD).header("Authorization", "Bearer " + jwt.createAccessToken(999L))
                .contentType("application/json").content(FORM)).andExpect(status().isUnauthorized());
        verifyNoInteractions(uploads, objects);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"size\":1}", "{\"contentType\":\"image/jpeg\"}",
            "{\"contentType\":null,\"size\":1}", "{\"contentType\":\"image/gif\",\"size\":1}",
            "{\"contentType\":42,\"size\":1}"})
    void rejectsInvalidUploadFields(String body) throws Exception {
        upload(body, 1).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(uploads);
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "0", "-1", "10485761", "1.2", "\"1\"", "true"})
    void rejectsInvalidSizes(String size) throws Exception {
        upload(PHOTO.replace("524288", size), 1).andExpect(status().isBadRequest());
        verifyNoInteractions(uploads);
    }

    @Test
    void signingFailureDoesNotChangeMember() throws Exception {
        when(uploads.getUploadUrl(anyString(), anyString(), anyLong())).thenThrow(new IllegalStateException());
        upload(PHOTO, 1).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        assertThat(jdbc.queryForObject("SELECT profile_image FROM member", String.class)).isNull();
    }

    @Test
    void acceptsSizeBoundaries() throws Exception {
        when(uploads.getUploadUrl(anyString(), anyString(), anyLong())).thenReturn("https://example.invalid/put");
        upload(PHOTO.replace("524288", "1").replace("jpeg", "png"), 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.imageKey").value(org.hamcrest.Matchers.endsWith(".png")));
        upload(PHOTO.replace("524288", "10485760").replace("jpeg", "webp"), 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.imageKey").value(org.hamcrest.Matchers.endsWith(".webp")));
    }

    @Test
    void preservesOnboardingValidation() throws Exception {
        for (String invalid : List.of(FORM.replace("true", "false"), FORM.replace("피콘사용자", "x".repeat(21)), FORM.replace("SHOOTING", "UNKNOWN"),
                FORM.replace("NATURAL", "BRIGHT"), FORM.replace("BRIGHT", "UNKNOWN"), FORM.replace("피콘사용자", " "))) {
            onboard(invalid).andExpect(status().isBadRequest());
        }
    }

    @Test
    void documentsProfileUploadAndOptionalKey() throws Exception {
        var response = mvc.perform(get("/api/v3/api-docs").with(httpBasic("swagger-test", "swagger-test")))
                .andExpect(status().isOk()).andReturn().getResponse();
        var doc = mapper.readTree(response.getContentAsByteArray());
        var operation = doc.path("paths").path(UPLOAD).path("post");
        assertThat(operation.at("/security/0").has("bearerAuth")).isTrue();
        var input = doc.at(operation.at("/requestBody/content/application~1json/schema/$ref").asText().substring(1));
        assertThat(input.path("required").valueStream().map(n -> n.asText()))
                .containsExactlyInAnyOrder("contentType", "size");
        assertThat(input.at("/properties/size/format").asText()).isEqualTo("int64");
        var schema = operation.at("/responses/200/content").iterator().next().path("schema");
        var wrapper = doc.at(schema.path("$ref").asText().substring(1));
        var result = doc.at(wrapper.at("/properties/result/$ref").asText().substring(1));
        assertThat(result.path("properties").propertyNames()).containsExactlyInAnyOrder("imageKey", "uploadUrl", "expiresIn");
        assertThat(result.at("/properties/expiresIn/format").asText()).isEqualTo("int64");
        var form = doc.at("/components/schemas/OnboardingRequest");
        assertThat(form.path("required").valueStream().map(n -> n.asText())).containsExactlyInAnyOrder(
                "termsAgreed", "privacyAgreed", "marketingAgreed", "nickname", "serviceType", "moods");
        assertThat(form.at("/properties/profileImageKey/type").valueStream().map(n -> n.asText()))
                .containsExactlyInAnyOrder("string", "null");
        assertThat(form.path("properties").has("moodsUnique")).isFalse();
        assertThat(input.at("/properties/contentType/type").asText()).isEqualTo("string");
        assertThat(result.at("/properties/uploadUrl/type").asText()).isEqualTo("string");
        assertThat(result.at("/properties/imageKey/type").asText()).isEqualTo("string");
    }

    @BeforeEach
    void setUp() {
        for (String table : List.of("review", "reservation", "proposal", "`request`", "favorite",
                "expert_specialty", "expert", "member_mood", "member")) {
            jdbc.update("DELETE FROM " + table);
        }
        member(1, null);
    }

    @Test
    void allowsIncompleteOnboardingWithExplicitNullsAndEmptyActivity() throws Exception {
        find(PATH, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.result.nickname").value(nullValue()))
                .andExpect(jsonPath("$.result.introduction").value(nullValue()))
                .andExpect(jsonPath("$.result.profileImage").value(nullValue()))
                .andExpect(jsonPath("$.result.serviceType").value(nullValue()))
                .andExpect(jsonPath("$.result.moods").isArray())
                .andExpect(jsonPath("$.result.moods").isEmpty())
                .andExpect(jsonPath("$.result.requestCount").value(0))
                .andExpect(jsonPath("$.result.reviewCount").value(0))
                .andExpect(jsonPath("$.result.favoriteCount").value(0));
        verifyNoInteractions(images);
    }

    @ParameterizedTest
    @EnumSource(ServiceType.class)
    void returnsOnlyOwnProfileAndMoods(ServiceType type) throws Exception {
        member(2, "Other");
        jdbc.update("""
                UPDATE member SET nickname = '치로', introduction = '소개', profile_image = 'profiles/1.jpg',
                    service_type = ?, onboarded_at = CURRENT_TIMESTAMP WHERE member_id = 1
                """, type.name());
        jdbc.update("""
                INSERT INTO member_mood (member_id, mood, created_at) VALUES
                    (1, 'CALM', CURRENT_TIMESTAMP), (2, 'BRIGHT', CURRENT_TIMESTAMP), (1, 'NATURAL', CURRENT_TIMESTAMP)
                """);
        when(images.getImageUrl("profiles/1.jpg")).thenReturn("https://example.invalid/1.jpg");
        find(PATH, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.nickname").value("치로"))
                .andExpect(jsonPath("$.result.profileImage").value("https://example.invalid/1.jpg"))
                .andExpect(jsonPath("$.result.introduction").value("소개"))
                .andExpect(jsonPath("$.result.serviceType").value(type.name()))
                .andExpect(jsonPath("$.result.moods", contains("CALM", "NATURAL")))
                .andExpect(jsonPath("$.result.kakaoId").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.result.phoneNumber").doesNotHaveJsonPath());
    }

    @Test
    void rejectsMissingOrInvalidAuthenticationAndUnknownMember() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(get(PATH).header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized());
        find(PATH, 999).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        verifyNoInteractions(images);
    }

    @Test
    void rejectsStoredUrlBeforeSigning() throws Exception {
        jdbc.update("UPDATE member SET profile_image = 'https://example.invalid/invalid' WHERE member_id = 1");
        find(PATH, 1).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        verifyNoInteractions(images);
    }

    @Test
    void matchesListsAndSeparatesWrittenFromReceivedReviews() throws Exception {
        jdbc.update("UPDATE member SET nickname = 'Viewer' WHERE member_id = 1");
        member(2, "Other");
        member(3, "Studio");
        member(4, "Second");
        member(5, "　");
        for (int id : List.of(1, 3, 4, 5)) {
            jdbc.update("INSERT INTO expert (member_id, created_at, updated_at) VALUES (?, NOW(), NOW())", id);
        }
        jdbc.update("""
                INSERT INTO `request` (request_id, member_id, title, service_type, status, created_at, updated_at)
                VALUES (10, 1, 'A', 'EDITING', 'RESERVED', NOW(), NOW()),
                       (11, 1, 'B', 'EDITING', 'CANCELLED', NOW(), NOW()),
                       (12, 1, 'C', 'EDITING', 'RESERVED', NOW(), NOW()),
                       (13, 2, 'D', 'EDITING', 'RESERVED', NOW(), NOW()),
                       (14, 2, 'E', 'EDITING', 'RESERVED', NOW(), NOW())
                """);
        // Request 10 has two proposals. Request 12 has no reservation and is displayed as UNKNOWN.
        reservation(100, 10, 3, "COMPLETED");
        reservation(101, 10, 4, "CANCELLED");
        reservation(102, 13, 1, "COMPLETED");
        reservation(103, 14, 1, "COMPLETED");
        for (int id : List.of(100, 102, 103)) {
            jdbc.update("INSERT INTO review (reservation_id, rating, created_at, updated_at) VALUES (?, 5, NOW(), NOW())", id);
        }
        jdbc.update("""
                INSERT INTO expert_specialty (member_id, name, base_price, created_at, updated_at)
                VALUES (3, 'SHOOTING', 10000, NOW(), NOW()), (3, 'EDITING', 5000, NOW(), NOW()),
                       (4, 'SHOOTING', 10000, NOW(), NOW())
                """);
        jdbc.update("""
                INSERT INTO favorite (member_id, expert_member_id, created_at)
                VALUES (1, 3, NOW()), (1, 4, NOW()), (1, 5, NOW()), (2, 3, NOW())
                """);
        find(PATH, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.requestCount").value(3))
                .andExpect(jsonPath("$.result.reviewCount").value(1))
                .andExpect(jsonPath("$.result.favoriteCount").value(2));
        find(PATH, 2).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.requestCount").value(2))
                .andExpect(jsonPath("$.result.reviewCount").value(2))
                .andExpect(jsonPath("$.result.favoriteCount").value(1));
        find(PATH + "/requests?size=1", 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.totalElements").value(3))
                .andExpect(jsonPath("$.result.inProgressCount").value(1))
                .andExpect(jsonPath("$.result.completedCount").value(2));
        find(PATH + "/favorites?size=1", 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.totalElements").value(2))
                .andExpect(jsonPath("$.result.tabCounts.all").value(2))
                .andExpect(jsonPath("$.result.tabCounts.shooting").value(2))
                .andExpect(jsonPath("$.result.tabCounts.editing").value(1));
    }

    @Test
    void documentsAuthenticatedGetAndResponseFields() throws Exception {
        var result = mvc.perform(get("/api/v3/api-docs").with(httpBasic("swagger-test", "swagger-test")))
                .andExpect(status().isOk()).andReturn();
        var doc = mapper.readTree(result.getResponse().getContentAsByteArray());
        var operation = doc.path("paths").path(PATH).path("get");
        assertThat(operation.path("security").path(0).has("bearerAuth")).isTrue();
        assertThat(operation.path("parameters").size()).isZero();
        assertThat(operation.has("requestBody")).isFalse();
        var unauthorized = mvc.perform(get(PATH)).andExpect(status().isUnauthorized()).andReturn();
        var errorExample = operation.at("/responses/401/content/application~1json/example");
        assertThat(errorExample).isEqualTo(mapper.readTree(unauthorized.getResponse().getContentAsByteArray()));
        var schema = operation.at("/responses/200/content").iterator().next().path("schema");
        var wrapper = doc.at(schema.path("$ref").asText().substring(1));
        var fields = doc.at(wrapper.at("/properties/result/$ref").asText().substring(1)).path("properties");
        assertThat(fields.propertyNames()).containsExactlyInAnyOrder("nickname", "profileImage", "introduction",
                "serviceType", "moods", "requestCount", "reviewCount", "favoriteCount");
        for (String name : List.of("nickname", "profileImage", "introduction", "serviceType")) {
            var field = fields.path(name);
            if (field.path("type").isArray()) {
                assertThat(field.path("type").valueStream().map(value -> value.asText()))
                        .as(name).contains("string", "null");
            } else {
                assertThat(field.path("nullable").asBoolean()).as(name).isTrue();
            }
        }
        assertThat(fields.path("serviceType").toString()).contains("SHOOTING_EDITING");
        assertThat(fields.at("/moods/items/enum").size()).isEqualTo(7);
    }

    private ResultActions find(String path, long id) throws Exception {
        return mvc.perform(get(path).header("Authorization", "Bearer " + jwt.createAccessToken(id)));
    }

    private void member(long id, String nickname) {
        jdbc.update("INSERT INTO member (member_id, nickname, created_at, updated_at) VALUES (?, ?, NOW(), NOW())",
                id, nickname);
    }

    private void reservation(long id, long request, long expert, String status) {
        jdbc.update("""
                INSERT INTO proposal (proposal_id, request_id, member_id, price, created_at, updated_at)
                VALUES (?, ?, ?, 10000, NOW(), NOW())
                """, id, request, expert);
        jdbc.update("""
                INSERT INTO reservation (reservation_id, proposal_id, status, reservation_date, reservation_time,
                                         created_at, updated_at) VALUES (?, ?, ?, '2026-12-12', '14:00:00', NOW(), NOW())
                """, id, id, status);
    }
}
