package cloud.picon.backend.domain.member;

import cloud.picon.backend.domain.member.entity.ServiceType;
import cloud.picon.backend.global.jwt.JwtProvider;
import cloud.picon.backend.global.s3.S3ImageUrlProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
