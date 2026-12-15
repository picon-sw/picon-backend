package cloud.picon.backend.domain.review;

import cloud.picon.backend.domain.review.service.ReviewRegistered;
import cloud.picon.backend.global.jwt.JwtProvider;
import cloud.picon.backend.global.s3.S3ImageUrlProvider;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:my-reviews;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=MEMBER",
        "app.claude.review-summary.refresh-enabled=false",
        "springdoc.api-docs.enabled=true",
        "app.swagger.username=swagger-test",
        "app.swagger.password=swagger-test"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@RecordApplicationEvents
class MyReviewApiIntegrationTest {
    private static final String ME = "/api/members/me";
    private static final String PATH = ME + "/reviews";
    private static final String KEY = "profiles/3/photo.jpg";
    private static final String URL = "https://example.invalid/profile";
    private static final String[] FIELDS = {"reviewId", "expertId", "expertNickname", "profileImage", "reservationId",
            "requestId", "serviceType", "rating", "reviewContent", "reviewTags", "createdAt"};

    @Autowired MockMvc mvc;
    @Autowired JwtProvider jwt;
    @Autowired JwtEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper mapper;
    @Autowired ApplicationEvents events;
    @MockitoBean S3ImageUrlProvider images;

    @BeforeAll
    static void prepareTags(@Autowired JdbcTemplate jdbc) throws Exception {
        // ReviewApiIntegrationTest와 동일하게 H2에서만 VARCHAR 바인딩의 JSON 이중 인코딩을 피한다.
        try (var connection = jdbc.getDataSource().getConnection()) {
            if (connection.getMetaData().getDatabaseProductName().equals("H2")) {
                jdbc.execute("ALTER TABLE review ALTER COLUMN review_tags VARCHAR");
            }
        }
    }

    @BeforeEach
    void setup() {
        for (String table : List.of("review", "reservation", "proposal", "`request`", "expert", "member")) {
            jdbc.update("DELETE FROM " + table);
        }
        jdbc.update("""
                INSERT INTO member (member_id, nickname, profile_image, created_at, updated_at)
                VALUES (1, '의뢰자', NULL, NOW(), NOW()), (2, '다른 회원', NULL, NOW(), NOW()),
                       (3, '서하', ?, NOW(), NOW()), (4, NULL, NULL, NOW(), NOW())
                """, KEY);
        jdbc.update("""
                INSERT INTO expert (member_id, created_at, updated_at)
                VALUES (1, NOW(), NOW()), (3, NOW(), NOW()), (4, NOW(), NOW())
                """);
        reservation(1, 1, 3, "SHOOTING");
        reservation(2, 1, 3, "EDITING");
        reservation(3, 1, 4, "SHOOTING");
        reservation(4, 2, 3, "EDITING");
        reservation(5, 2, 1, "SHOOTING");
        when(images.getImageUrl(KEY)).thenReturn(URL);
    }

    private void reservation(int id, int author, int expert, String type) {
        jdbc.update("""
                INSERT INTO `request` (request_id, member_id, title, service_type, status, created_at, updated_at)
                VALUES (?, ?, '의뢰', ?, 'RESERVED', NOW(), NOW())
                """, 10 + id, author, type);
        jdbc.update("""
                INSERT INTO proposal (proposal_id, request_id, member_id, price, created_at, updated_at)
                VALUES (?, ?, ?, 10000, NOW(), NOW())
                """, 20 + id, 10 + id, expert);
        jdbc.update("""
                INSERT INTO reservation (reservation_id, proposal_id, status, reservation_date, reservation_time,
                                         created_at, updated_at) VALUES (?, ?, 'COMPLETED', '2025-01-01', '14:00:00', NOW(), NOW())
                """, 30 + id, 20 + id);
    }

    private void reviews() {
        jdbc.update("""
                INSERT INTO review (review_id, reservation_id, rating, review_tags, review_content, created_at, updated_at)
                VALUES (41, 31, 5, '["친절","자연스러움","친절"]', '좋아요', '2025-01-02 03:00:00', NOW()),
                       (42, 32, 4, '["보정"]', '', '2025-01-02 03:00:00', NOW()),
                       (43, 33, 3, '["소통","시간"]', NULL, '2025-01-01 06:00:00', NOW()),
                       (44, 34, 2, '[]', '다른 회원 작성', NOW(), NOW()),
                       (45, 35, 1, NULL, NULL, NOW(), NOW())
                """);
    }

    private String bearer(long id) {
        return "Bearer " + jwt.createAccessToken(id);
    }

    private ResultActions find(long id, String query) throws Exception {
        return mvc.perform(get(PATH + query).header("Authorization", bearer(id)));
    }

    private JsonNode result(ResultActions actions) throws Exception {
        var response = actions.andExpect(jsonPath("$.isSuccess").value(true)).andReturn().getResponse();
        return mapper.readTree(response.getContentAsByteArray()).path("result");
    }

    private void checkCount(long member, int count) throws Exception {
        mvc.perform(get(ME).header("Authorization", bearer(member)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.reviewCount").value(count));
        for (String query : List.of("?size=1", "?size=3", "?size=10", "?page=1&size=1", "?page=100")) {
            find(member, query).andExpect(status().isOk()).andExpect(jsonPath("$.result.totalElements").value(count));
        }
    }

    @Test
    void separatesWrittenAndReceivedReviewsAndMatchesMyPage() throws Exception {
        reviews();
        find(1, "?memberId=2").andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].reviewId", contains(42, 41, 43)))
                .andExpect(jsonPath("$.result.content[*].expertId", contains(3, 3, 4)));
        find(2, "").andExpect(jsonPath("$.result.content[*].reviewId", contains(45, 44)));
        checkCount(1, 3);
        checkCount(2, 2);
        checkCount(3, 0);
        assertThat(events.stream(ReviewRegistered.class)).isEmpty();
    }

    @Test
    void pagesByReviewAndPreservesTagOrderDuplicatesAndContent() throws Exception {
        reviews();
        var page = result(find(1, "?size=2").andExpect(status().isOk()).andExpect(jsonPath("$.code").value("OK")));
        assertThat(page.path("totalElements").asLong()).isEqualTo(3);
        assertThat(page.path("totalPages").asLong()).isEqualTo(2);
        assertThat(page.path("last").asBoolean()).isFalse();
        assertThat(page.path("content").size()).isEqualTo(2);
        assertThat(page.at("/content/0")).isEqualTo(mapper.readTree("""
                {"reviewId":42,"expertId":3,"expertNickname":"서하","profileImage":"https://example.invalid/profile",
                 "reservationId":32,"requestId":12,"serviceType":"EDITING","rating":4,"reviewContent":"",
                 "reviewTags":["보정"],"createdAt":"2025-01-02T03:00:00Z"}
                """));
        assertThat(page.at("/content/1")).isEqualTo(mapper.readTree("""
                {"reviewId":41,"expertId":3,"expertNickname":"서하","profileImage":"https://example.invalid/profile",
                 "reservationId":31,"requestId":11,"serviceType":"SHOOTING","rating":5,"reviewContent":"좋아요",
                 "reviewTags":["친절","자연스러움","친절"],"createdAt":"2025-01-02T03:00:00Z"}
                """));
        verify(images).getImageUrl(KEY);
        var last = result(find(1, "?page=1&size=2").andExpect(status().isOk()));
        assertThat(last.path("last").asBoolean()).isTrue();
        assertThat(last.path("content").size()).isOne();
        var item = last.at("/content/0");
        assertThat(item.propertyNames()).containsExactlyInAnyOrder(FIELDS);
        assertThat(item.path("reviewTags")).isEqualTo(mapper.readTree("[\"소통\",\"시간\"]"));
        for (String field : List.of("expertNickname", "profileImage", "reviewContent")) {
            assertThat(item.path(field).isNull()).isTrue();
        }
        verifyNoMoreInteractions(images);
    }

    @Test
    void previewMatchesResponseContract() throws Exception {
        reviews();
        var response = find(1, "?page=0&size=1").andExpect(status().isOk()).andReturn().getResponse();
        assertThat(mapper.readTree(response.getContentAsByteArray())).isEqualTo(mapper.readTree("""
                {"isSuccess":true,"code":"OK","message":"요청에 성공했습니다.",
                 "result":{"content":[{"reviewId":42,"expertId":3,"expertNickname":"서하",
                           "profileImage":"https://example.invalid/profile","reservationId":32,"requestId":12,
                           "serviceType":"EDITING","rating":4,"reviewContent":"","reviewTags":["보정"],
                           "createdAt":"2025-01-02T03:00:00Z"}],
                           "page":0,"size":1,"totalElements":3,"totalPages":3,"last":false}}
                """));
    }

    @Test
    void distinguishesMissingAndEmptyTags() throws Exception {
        reviews();
        var page = result(find(2, "?size=100").andExpect(status().isOk()));
        assertThat(page.at("/content/0/reviewTags").isNull()).isTrue();
        assertThat(page.at("/content/1/reviewTags")).isEqualTo(mapper.readTree("[]"));
    }

    @Test
    void emptyAndOutOfRangeKeepCountsAndSkipSigning() throws Exception {
        assertThat(result(find(1, "").andExpect(status().isOk()))).isEqualTo(mapper.readTree("""
                {"content":[],"page":0,"size":10,"totalElements":0,"totalPages":0,"last":true}
                """));
        reviews();
        assertThat(result(find(1, "?page=2147483647&size=2").andExpect(status().isOk())))
                .isEqualTo(mapper.readTree("""
                        {"content":[],"page":2147483647,"size":2,"totalElements":3,"totalPages":2,"last":true}
                        """));
        verifyNoInteractions(images);
    }

    @Test
    void onlySignsCurrentPageAndRejectsStoredUrls() throws Exception {
        reviews();
        jdbc.update("UPDATE member SET profile_image='  ' WHERE member_id=4");
        var page = result(find(1, "?page=2&size=1").andExpect(status().isOk()));
        assertThat(page.at("/content/0/profileImage").isNull()).isTrue();
        jdbc.update("UPDATE member SET profile_image='https://example.invalid/key' WHERE member_id=3");
        find(1, "").andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        verifyNoInteractions(images);
    }

    @Test
    void handlesSigningFailure() throws Exception {
        reviews();
        when(images.getImageUrl(KEY)).thenThrow(new IllegalStateException());
        find(1, "").andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("서버 오류가 발생했습니다."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "size=0", "size=-1", "size=101", "page=x", "size=1.5",
            "page=2147483648", "size=2147483648"})
    void rejectsInvalidPagination(String query) throws Exception {
        find(1, "?" + query).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value("요청 값이 올바르지 않습니다."));
    }

    @Test
    void rejectsMissingUnknownExpiredAndTamperedAuthentication() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        find(999, "").andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("로그인이 필요합니다."));
        var claims = JwtClaimsSet.builder().subject("1").issuedAt(Instant.now().minusSeconds(7200))
                .expiresAt(Instant.now().minusSeconds(3600)).build();
        String expired = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        String token = jwt.createAccessToken(1L);
        int signature = token.lastIndexOf('.') + 1;
        String tampered = token.substring(0, signature) + (token.charAt(signature) == 'A' ? 'B' : 'A')
                + token.substring(signature + 1);
        for (String invalid : List.of(expired, tampered)) {
            mvc.perform(get(PATH).header("Authorization", "Bearer " + invalid))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        }
    }

    @Test
    void registrationUpdatesBothListsAndMyPageOnce() throws Exception {
        checkCount(1, 0);
        String path = "/api/reservations/31/reviews";
        String body = """
                {"rating":5,"reviewTags":["친절","소통"],"reviewContent":"좋았어요"}
                """;
        var created = result(mvc.perform(post(path).header("Authorization", bearer(1))
                .contentType("application/json").content(body)).andExpect(status().isCreated()));
        checkCount(1, 1);
        var mine = result(find(1, "?size=1").andExpect(status().isOk())).at("/content/0");
        var received = result(mvc.perform(get("/api/experts/3/reviews").header("Authorization", bearer(1)))
                .andExpect(status().isOk())).at("/content/0");
        for (String field : List.of("reviewId", "rating", "reviewTags", "reviewContent", "createdAt")) {
            assertThat(mine.path(field)).isEqualTo(created.path(field)).isEqualTo(received.path(field));
        }
        assertThat(mine.path("expertId").asLong()).isEqualTo(3);
        assertThat(mine.path("createdAt").asText()).endsWith("Z");
        mvc.perform(post(path).header("Authorization", bearer(1)).contentType("application/json").content(body))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("REVIEW_ALREADY_EXISTS"));
        assertThat(events.stream(ReviewRegistered.class).count()).isOne();
    }

    @Test
    void documentsJwtPageAndReviewContract() throws Exception {
        var doc = mapper.readTree(mvc.perform(get("/api/v3/api-docs").with(httpBasic("swagger-test", "swagger-test")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
        var op = doc.path("paths").path(PATH).path("get");
        assertThat(op.at("/security/0").has("bearerAuth")).isTrue();
        assertThat(op.has("requestBody")).isFalse();
        assertThat(op.path("responses").propertyNames()).contains("200", "400", "401", "500");
        assertThat(op.path("parameters").valueStream().map(n -> n.path("name").asText()))
                .containsExactlyInAnyOrder("page", "size");
        for (var param : op.path("parameters")) {
            boolean size = param.path("name").asText().equals("size");
            assertThat(param.path("required").asBoolean(false)).isFalse();
            assertThat(param.at("/schema/default").asInt()).isEqualTo(size ? 10 : 0);
            assertThat(param.at("/schema/minimum").asInt()).isEqualTo(size ? 1 : 0);
            if (size) {
                assertThat(param.at("/schema/maximum").asInt()).isEqualTo(100);
            }
        }
        var schema = op.at("/responses/200/content").iterator().next().path("schema");
        var wrapper = doc.at(schema.path("$ref").asText().substring(1));
        var page = doc.at(wrapper.at("/properties/result/$ref").asText().substring(1)).path("properties");
        assertThat(page.propertyNames()).containsExactlyInAnyOrder("content", "page", "size", "totalElements", "totalPages", "last");
        assertThat(page.at("/totalElements/format").asText()).isEqualTo("int64");
        assertThat(page.at("/totalPages/format").asText()).isEqualTo("int64");
        var item = doc.at(page.at("/content/items/$ref").asText().substring(1));
        assertThat(item.path("required").valueStream().map(JsonNode::asText)).containsExactlyInAnyOrder(FIELDS);
        var fields = item.path("properties");
        assertThat(fields.propertyNames()).containsExactlyInAnyOrder(FIELDS);
        for (String id : List.of("reviewId", "expertId", "reservationId", "requestId")) {
            assertThat(fields.path(id).path("format").asText()).isEqualTo("int64");
        }
        assertThat(fields.at("/rating/type").asText()).isEqualTo("integer");
        assertThat(fields.at("/rating/minimum").asInt()).isOne();
        assertThat(fields.at("/rating/maximum").asInt()).isEqualTo(5);
        assertThat(fields.at("/createdAt/format").asText()).isEqualTo("date-time");
        assertThat(fields.at("/serviceType/enum").valueStream().map(JsonNode::asText))
                .containsExactlyInAnyOrder("SHOOTING", "EDITING");
        for (String name : List.of("expertNickname", "profileImage", "reviewContent", "reviewTags")) {
            var field = fields.path(name);
            assertThat(field.path("type").valueStream().map(JsonNode::asText))
                    .as(field.toString()).containsExactlyInAnyOrder(name.equals("reviewTags") ? "array" : "string", "null");
        }
        assertThat(fields.at("/reviewTags/items/type").asText()).isEqualTo("string");
    }
}
