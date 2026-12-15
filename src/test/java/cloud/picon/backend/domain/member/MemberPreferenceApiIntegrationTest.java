package cloud.picon.backend.domain.member;

import cloud.picon.backend.domain.member.entity.MemberMood;
import cloud.picon.backend.domain.member.repository.MemberMoodRepository;
import cloud.picon.backend.global.jwt.JwtProvider;
import cloud.picon.backend.global.s3.S3ImageUrlProvider;
import jakarta.persistence.EntityManager;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

import static java.util.concurrent.TimeUnit.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:preferences-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=MEMBER",
        "springdoc.api-docs.enabled=true",
        "app.swagger.username=swagger-test",
        "app.swagger.password=swagger-test"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class MemberPreferenceApiIntegrationTest {
    private static final String ME = "/api/members/me";
    private static final String PATH = ME + "/preferences";
    private static final String A = """
            {"serviceType":"SHOOTING","moods":["BRIGHT","NATURAL"]}
            """;
    private static final String B = """
            {"serviceType":"EDITING","moods":["CALM","DREAMY"]}
            """;
    private static final String ONBOARD = """
            {"termsAgreed":true,"privacyAgreed":true,"marketingAgreed":true,
             "nickname":"회원","birth":"1999-01-01","gender":"FEMALE","phoneNumber":"01012345678",
             "serviceType":"SHOOTING","moods":["BRIGHT","NATURAL"]}
            """;
    private static final String SUCCESS = """
            {"isSuccess":true,"code":"OK","message":"요청에 성공했습니다."}
            """;

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtProvider jwt;
    @Autowired JwtEncoder encoder;
    @Autowired JsonMapper mapper;
    @Autowired EntityManager em;
    @MockitoBean S3ImageUrlProvider images;
    @MockitoSpyBean MemberMoodRepository moods;

    @BeforeEach
    void setup() throws Exception {
        for (String table : List.of("review", "reservation", "proposal", "`request`", "favorite",
                "expert_specialty", "expert", "member_mood", "member")) {
            jdbc.update("DELETE FROM " + table);
        }
        jdbc.update("""
                INSERT INTO member (member_id, kakao_id, created_at, updated_at)
                VALUES (1, 101, NOW(), NOW()), (2, 102, NOW(), NOW()), (3, 103, NOW(), NOW())
                """);
        send(1, ME + "/onboarding", ONBOARD).andExpect(status().isOk());
        send(2, ME + "/onboarding", ONBOARD.replace("회원", "다른회원")).andExpect(status().isOk());
        jdbc.update("UPDATE member SET introduction = '소개', profile_image = 'profiles/1.jpg' WHERE member_id = 1");
        when(images.getImageUrl("profiles/1.jpg")).thenReturn("https://example.invalid/1.jpg");
    }

    private ResultActions send(long id, String path, String body) throws Exception {
        return mvc.perform(put(path).header("Authorization", "Bearer " + jwt.createAccessToken(id))
                .contentType("application/json").content(body));
    }

    private void replace(String body) throws Exception {
        var result = send(1, PATH, body).andExpect(status().isOk()).andReturn();
        assertThat(mapper.readTree(result.getResponse().getContentAsByteArray())).isEqualTo(mapper.readTree(SUCCESS));
    }

    private void state(long id, String type, String... expected) {
        assertThat(jdbc.queryForObject("SELECT service_type FROM member WHERE member_id=?", String.class, id))
                .isEqualTo(type);
        assertThat(jdbc.queryForList("SELECT mood FROM member_mood WHERE member_id=?", String.class, id))
                .containsExactlyInAnyOrder(expected);
    }

    private Map<String, Object> profile() {
        var row = jdbc.queryForMap("SELECT * FROM member WHERE member_id=1");
        row.remove("service_type");
        row.remove("updated_at");
        return row;
    }

    private JsonNode page() throws Exception {
        var result = mvc.perform(get(ME).header("Authorization", "Bearer " + jwt.createAccessToken(1L)))
                .andExpect(status().isOk()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsByteArray()).path("result");
    }

    @Test
    void preservesProfileAgreementsAndActivityWhenReplacingOverlappingMoods() throws Exception {
        jdbc.update("INSERT INTO expert (member_id, created_at, updated_at) VALUES (2, NOW(), NOW())");
        jdbc.update("""
                INSERT INTO `request` (request_id, member_id, title, service_type, status, created_at, updated_at)
                VALUES (10, 1, 'A', 'EDITING', 'RESERVED', NOW(), NOW())
                """);
        reservation(100, 10, 2, "COMPLETED");
        jdbc.update("INSERT INTO review (reservation_id,rating,created_at,updated_at) VALUES (100,5,NOW(),NOW())");
        jdbc.update("""
                INSERT INTO expert_specialty (member_id, name, base_price, created_at, updated_at)
                VALUES (2, 'SHOOTING', 10000, NOW(), NOW())
                """);
        jdbc.update("INSERT INTO favorite (member_id, expert_member_id, created_at) VALUES (1,2,NOW())");
        var original = profile();
        var before = page();
        assertThat(before.path("serviceType").asText()).isEqualTo("SHOOTING");
        assertThat(before.path("moods")).isEqualTo(mapper.readTree(A).path("moods"));
        assertThat(before.path("profileImage").asText()).isEqualTo("https://example.invalid/1.jpg");
        for (String count : List.of("requestCount", "reviewCount", "favoriteCount")) {
            assertThat(before.path(count).asInt()).isOne();
        }
        replace(B.replace("DREAMY", "NATURAL"));
        state(1, "EDITING", "NATURAL", "CALM");
        var after = page();
        assertThat(after.path("serviceType").asText()).isEqualTo("EDITING");
        assertThat(after.path("moods").valueStream().map(JsonNode::asText))
                .containsExactly("NATURAL", "CALM");
        for (String key : List.of("nickname", "profileImage", "introduction", "requestCount", "reviewCount", "favoriteCount")) {
            assertThat(after.get(key)).isNotNull().isEqualTo(before.get(key));
        }
        send(1, ME + "/onboarding", ONBOARD).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS"));
        assertThat(profile()).isEqualTo(original);
    }

    @Test
    void changesTypeAndMoodIndependentlyAndSkipsUnchangedRows() throws Exception {
        var original = profile();
        String both = A.replace("SHOOTING", "SHOOTING_EDITING");
        replace(both);
        var rows = jdbc.queryForList("SELECT * FROM member_mood WHERE member_id=1 ORDER BY member_mood_id");
        replace(both);
        replace(both.replace("\"BRIGHT\",\"NATURAL\"", "\"NATURAL\",\"BRIGHT\""));
        state(1, "SHOOTING_EDITING", "BRIGHT", "NATURAL");
        assertThat(jdbc.queryForList("SELECT * FROM member_mood WHERE member_id=1 ORDER BY member_mood_id"))
                .isEqualTo(rows);
        assertThat(profile()).isEqualTo(original);
        replace("""
                {"serviceType":"SHOOTING_EDITING","moods":["SOPHISTICATED"]}
                """);
        state(1, "SHOOTING_EDITING", "SOPHISTICATED");
        replace("""
                {"serviceType":"SHOOTING","moods":["SOPHISTICATED","DISTINCTIVE","DRAMATIC"]}
                """);
        state(1, "SHOOTING", "SOPHISTICATED", "DISTINCTIVE", "DRAMATIC");
        replace(B);
        state(1, "EDITING", "CALM", "DREAMY");
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "0", "\"0\"", "true", "\"\"", "\" \"", "\"editing\"", "\"UNKNOWN\"", "[]"})
    void invalidType(String value) throws Exception {
        invalid(B.replace("\"EDITING\"", value));
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "[]", "[null]", "[\"CALM\",null]", "[0]", "[\"0\"]", "[true]",
            "\"CALM\"", "[\"calm\"]", "[\"FILM\"]", "[\"CALM\",\"CALM\"]",
            "[\"CALM\",\"BRIGHT\",\"DREAMY\",\"NATURAL\"]"})
    void invalidMoods(String value) throws Exception {
        invalid(B.replace("[\"CALM\",\"DREAMY\"]", value));
    }

    @Test
    void requiresBothFieldsAndBody() throws Exception {
        invalid("{\"moods\":[\"CALM\"]}");
        invalid("{\"serviceType\":\"EDITING\"}");
        invalid("");
    }

    private void invalid(String body) throws Exception {
        send(1, PATH, body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        state(1, "SHOOTING", "BRIGHT", "NATURAL");
    }

    @Test
    void targetsOnlyPrincipalAndRequiresOnboarding() throws Exception {
        send(1, PATH + "?memberId=2", B.replace("{", "{\"memberId\":2,")).andExpect(status().isOk());
        state(1, "EDITING", "CALM", "DREAMY");
        state(2, "SHOOTING", "BRIGHT", "NATURAL");
        send(3, PATH, B).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATUS"));
        state(3, null);
        assertThat(jdbc.queryForObject("SELECT onboarded_at FROM member WHERE member_id=3", Object.class)).isNull();
    }

    @Test
    void rejectsMissingUnknownExpiredAndTamperedAuthentication() throws Exception {
        mvc.perform(put(PATH).contentType("application/json").content(B)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        send(999, PATH, B).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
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
            mvc.perform(put(PATH).contentType("application/json").content(B).header("Authorization", "Bearer " + invalid))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        }
    }

    @Test
    void rollsBackFlushedChangesOnRealUniqueViolation() throws Exception {
        var flushed = new AtomicBoolean();
        // 테스트에서만 첫 신규 Mood 저장과 변경 SQL을 flush한 뒤 실제 UNIQUE 위반을 유발한다.
        doAnswer(call -> {
            MemberMood added = call.getArgument(0);
            em.persist(added);
            em.flush();
            state(1, "EDITING", "CALM");
            flushed.set(true);
            return jdbc.update("INSERT INTO member_mood(member_id,mood,created_at) VALUES(1,'CALM',NOW())");
        }).when(moods).save(any(MemberMood.class));
        send(1, PATH, B).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        assertThat(flushed).isTrue();
        state(1, "SHOOTING", "BRIGHT", "NATURAL");
    }

    @Test
    void serializesConflictingRequestsAndIdenticalRequests() throws Exception {
        replace(A.replace("SHOOTING", "SHOOTING_EDITING"));
        concurrent(A, B);
        String type = jdbc.queryForObject("SELECT service_type FROM member WHERE member_id=1", String.class);
        if ("SHOOTING".equals(type)) {
            state(1, "SHOOTING", "BRIGHT", "NATURAL");
        } else {
            state(1, "EDITING", "CALM", "DREAMY");
        }
        replace(A);
        concurrent(B, B);
        state(1, "EDITING", "CALM", "DREAMY");
    }

    private void concurrent(String first, String second) throws Exception {
        var start = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> { start.await(10, SECONDS); replace(first); return null; });
            var b = pool.submit(() -> { start.await(10, SECONDS); replace(second); return null; });
            a.get(20, SECONDS);
            b.get(20, SECONDS);
        }
    }

    @Test
    void memberLockBlocksOnlySameMember() throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<?> waiting;
            try (var connection = jdbc.getDataSource().getConnection(); var statement = connection.createStatement()) {
                connection.setAutoCommit(false);
                try {
                    statement.executeQuery("SELECT member_id FROM member WHERE member_id=1 FOR UPDATE").close();
                    var started = new CountDownLatch(1);
                    waiting = pool.submit(() -> {
                        started.countDown();
                        replace(B);
                        return null;
                    });
                    assertThat(started.await(5, SECONDS)).isTrue();
                    pool.submit(() -> {
                        send(2, PATH, B).andExpect(status().isOk());
                        return null;
                    }).get(10, SECONDS);
                    assertThatThrownBy(() -> waiting.get(250, MILLISECONDS)).isInstanceOf(TimeoutException.class);
                    state(2, "EDITING", "CALM", "DREAMY");
                } finally {
                    connection.rollback();
                }
            }
            waiting.get(10, SECONDS);
            state(1, "EDITING", "CALM", "DREAMY");
        }
    }

    @Test
    void onboardingStillValidatesAndSerializes() throws Exception {
        String path = ME + "/onboarding";
        for (String bad : List.of(ONBOARD.replace("BRIGHT", "NATURAL"), ONBOARD.replace("회원", " "),
                ONBOARD.replace("true", "false"), ONBOARD.replace("\"BRIGHT\",\"NATURAL\"", ""))) {
            send(3, path, bad).andExpect(status().isBadRequest());
        }
        var gate = new CyclicBarrier(2);
        Callable<Integer> attempt = () -> {
            gate.await(5, SECONDS);
            return send(3, path, ONBOARD).andReturn().getResponse().getStatus();
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(attempt);
            var b = pool.submit(attempt);
            assertThat(List.of(a.get(15, SECONDS), b.get(15, SECONDS))).containsExactlyInAnyOrder(200, 409);
        }
        state(3, "SHOOTING", "BRIGHT", "NATURAL");
    }

    @Test
    void documentsReplacementContract() throws Exception {
        var response = mvc.perform(get("/api/v3/api-docs").with(httpBasic("swagger-test", "swagger-test")))
                .andExpect(status().isOk()).andReturn().getResponse();
        var doc = mapper.readTree(response.getContentAsByteArray());
        var op = doc.path("paths").path(PATH).path("put");
        assertThat(op.at("/security/0/bearerAuth").isArray()).isTrue();
        assertThat(op.at("/requestBody/required").asBoolean()).isTrue();
        var ref = op.at("/requestBody/content/application~1json/schema/$ref");
        var schema = doc.at(ref.asText().substring(1));
        assertThat(schema.path("required").valueStream().map(JsonNode::asText))
                .containsExactlyInAnyOrder("serviceType", "moods");
        assertThat(schema.path("properties").size()).isEqualTo(2);
        assertThat(schema.at("/properties/serviceType/enum").valueStream().map(JsonNode::asText))
                .containsExactlyInAnyOrder("SHOOTING", "EDITING", "SHOOTING_EDITING");
        var array = schema.at("/properties/moods");
        assertThat(array.path("minItems").asInt()).isOne();
        assertThat(array.path("maxItems").asInt()).isEqualTo(3);
        assertThat(array.path("uniqueItems").asBoolean()).isTrue();
        assertThat(array.at("/items/enum").valueStream().map(JsonNode::asText)).containsExactlyInAnyOrder(
                "BRIGHT", "NATURAL", "CALM", "SOPHISTICATED", "DREAMY", "DISTINCTIVE", "DRAMATIC");
        var responses = op.path("responses");
        assertThat(responses.at("/200/content/application~1json/example")).isEqualTo(mapper.readTree(SUCCESS));
        Map.of(400, "INVALID_REQUEST", 401, "UNAUTHORIZED", 409, "INVALID_STATUS", 500, "INTERNAL_ERROR")
                .forEach((status, code) -> assertThat(responses.at("/" + status + "/content/application~1json/example/code")
                        .asText()).isEqualTo(code));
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
