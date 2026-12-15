package cloud.picon.backend.domain.contest;

import cloud.picon.backend.global.jwt.JwtProvider;
import cloud.picon.backend.global.s3.S3ImageUrlProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:my-contest-votes;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=MEMBER",
        "springdoc.api-docs.enabled=true",
        "app.swagger.username=swagger-test",
        "app.swagger.password=swagger-test"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class MyContestVoteApiIntegrationTest {
    private static final String PATH = "/api/members/me/contest-votes";
    private static final String VOTE = "/api/contest-entries/11/vote";
    private static final String[] FIELDS = {"entryId", "title", "imageUrl", "authorName", "category", "voteCount",
            "votedAt", "contestId", "contestTitle", "contestStatus", "startDate", "endDate"};
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtProvider jwt;
    @Autowired JwtEncoder encoder;
    @Autowired JsonMapper mapper;
    @MockitoBean Clock clock;
    @MockitoBean S3ImageUrlProvider images;

    @BeforeEach
    void setup() {
        when(clock.instant()).thenReturn(Instant.parse("2025-01-02T00:00:00Z"));
        for (String table : List.of("contest_vote", "contest_entry", "contest", "expert", "member")) {
            jdbc.update("DELETE FROM " + table);
        }
        for (int id = 1; id <= 5; id++) {
            jdbc.update("INSERT INTO member (member_id, nickname, created_at, updated_at) VALUES (?, ?, NOW(), NOW())",
                    id, id == 4 ? "작가" : null);
        }
        jdbc.update("INSERT INTO expert (member_id, created_at, updated_at) VALUES (4, NOW(), NOW()), (5, NOW(), NOW())");
        jdbc.update("""
                INSERT INTO contest (contest_id, title, description, status, start_date, end_date, created_at, updated_at)
                VALUES (1, '겨울', 'A', 'OPEN', '2025-01-01', '2025-01-03', NOW(), NOW()),
                       (2, '가을', 'B', 'CLOSED', '2024-10-01', '2024-10-31', NOW(), NOW())
                """);
        jdbc.update("""
                INSERT INTO contest_entry (entry_id, contest_id, expert_id, category, title, image_key, created_at, updated_at)
                VALUES (11, 1, 4, 'SHOOTING', '눈', 'contest/a.jpg', '2025-01-01 01:00:00', NOW()),
                       (12, 1, 5, 'EDITING', '달', 'contest/b.jpg', '2025-01-01 02:00:00', NOW()),
                       (13, 2, 4, 'EDITING', '숲', 'contest/c.jpg', '2024-10-01 00:00:00', NOW())
                """);
        when(images.getImageUrl("contest/a.jpg")).thenReturn("https://example.invalid/a");
        when(images.getImageUrl("contest/b.jpg")).thenReturn("https://example.invalid/b");
        when(images.getImageUrl("contest/c.jpg")).thenReturn("https://example.invalid/c");
    }

    private void vote(int member, int entry, String time) {
        jdbc.update("INSERT INTO contest_vote (member_id, entry_id, created_at) VALUES (?, ?, ?)", member, entry, time);
    }

    private String bearer(long id) {
        return "Bearer " + jwt.createAccessToken(id);
    }

    private ResultActions find(long id, String query) throws Exception {
        return mvc.perform(get(PATH + query).header("Authorization", bearer(id)));
    }

    private JsonNode result(ResultActions actions) throws Exception {
        var response = actions.andExpect(status().isOk()).andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("OK")).andReturn().getResponse();
        return mapper.readTree(response.getContentAsByteArray()).path("result");
    }

    @Test
    void separatesOwnVotesFromAllVotersAndReturnsOnlyPublicFields() throws Exception {
        vote(1, 11, "2025-01-02 03:00:00");
        vote(2, 11, "2025-01-02 03:00:01");
        vote(3, 11, "2025-01-02 03:00:02");
        vote(2, 12, "2025-01-02 03:00:03");
        var page = result(find(1, "?memberId=2"));
        assertThat(page.propertyNames()).containsExactlyInAnyOrder("content", "page", "size", "totalElements", "totalPages", "last");
        assertThat(page.path("totalElements").asLong()).isOne();
        assertThat(page.path("content").size()).isOne();
        var item = page.at("/content/0");
        assertThat(item.propertyNames()).containsExactlyInAnyOrder(FIELDS);
        assertThat(item).isEqualTo(mapper.readTree("""
                {"entryId":11,"title":"눈","imageUrl":"https://example.invalid/a","authorName":"작가",
                 "category":"SHOOTING","voteCount":3,"votedAt":"2025-01-02T03:00:00Z",
                 "contestId":1,"contestTitle":"겨울","contestStatus":"OPEN",
                 "startDate":"2025-01-01","endDate":"2025-01-03"}
                """));
        verify(images).getImageUrl("contest/a.jpg");
        verifyNoMoreInteractions(images);
        find(2, "").andExpect(status().isOk())
                .andExpect(jsonPath("$.result.totalElements").value(2))
                .andExpect(jsonPath("$.result.content[*].entryId", contains(12, 11)))
                .andExpect(jsonPath("$.result.content[*].voteCount", contains(1, 3)))
                .andExpect(jsonPath("$.result.content[0].category").value("EDITING"))
                .andExpect(jsonPath("$.result.content[0].authorName").hasJsonPath())
                .andExpect(jsonPath("$.result.content[0].authorName").value(nullValue()));
    }

    @Test
    void pagesByVoteTimeThenVoteIdAcrossRounds() throws Exception {
        vote(1, 12, "2025-01-02 00:00:00");
        vote(1, 11, "2025-01-02 00:00:00");
        vote(1, 13, "2024-10-02 00:00:00");
        find(1, "?size=2").andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].entryId", contains(11, 12)))
                .andExpect(jsonPath("$.result.totalElements").value(3))
                .andExpect(jsonPath("$.result.totalPages").value(2))
                .andExpect(jsonPath("$.result.last").value(false));
        verify(images, never()).getImageUrl("contest/c.jpg");
        find(1, "?page=1&size=2").andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].entryId", contains(13)))
                .andExpect(jsonPath("$.result.content[0].contestStatus").value("CLOSED"))
                .andExpect(jsonPath("$.result.content[0].contestTitle").value("가을"))
                .andExpect(jsonPath("$.result.last").value(true));
        find(1, "?page=2&size=2").andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content").isEmpty())
                .andExpect(jsonPath("$.result.totalElements").value(3))
                .andExpect(jsonPath("$.result.totalPages").value(2))
                .andExpect(jsonPath("$.result.last").value(true));
        find(1, "?size=1&page=1").andExpect(jsonPath("$.result.content[*].entryId", contains(12)));
        find(1, "?size=100").andExpect(jsonPath("$.result.content[*].entryId", contains(11, 12, 13)));
    }

    @Test
    void emptyPageUsesDefaultsWithoutSigning() throws Exception {
        vote(2, 11, "2025-01-02 00:00:00");
        assertThat(result(find(1, ""))).isEqualTo(mapper.readTree("""
                {"content":[],"page":0,"size":10,"totalElements":0,"totalPages":0,"last":true}
                """));
        verifyNoInteractions(images);
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "size=0", "size=101", "page=x", "size=1.5", "page=2147483648"})
    void rejectsInvalidPage(String query) throws Exception {
        find(1, "?" + query).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void requiresAuthenticatedExistingMember() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get(PATH).header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized());
        find(999, "").andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void rejectsExpiredAndTamperedTokens() throws Exception {
        var claims = JwtClaimsSet.builder().subject("1").issuedAt(Instant.now().minusSeconds(7200))
                .expiresAt(Instant.now().minusSeconds(3600)).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String expired = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        String valid = jwt.createAccessToken(1L);
        int signature = valid.lastIndexOf('.') + 1;
        String tampered = valid.substring(0, signature) + (valid.charAt(signature) == 'A' ? 'B' : 'A')
                + valid.substring(signature + 1);
        for (String token : List.of(expired, tampered)) {
            mvc.perform(get(PATH).header("Authorization", "Bearer " + token))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        }
    }

    @Test
    void signingFailureUsesCommonError() throws Exception {
        vote(1, 11, "2025-01-02 00:00:00");
        when(images.getImageUrl("contest/a.jpg")).thenThrow(new IllegalStateException());
        find(1, "").andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
    }

    @ParameterizedTest
    @CsvSource({
            "UPCOMING,2024-12-31T14:59:59Z,UPCOMING",
            "OPEN,2024-12-31T14:59:59Z,UPCOMING",
            "UPCOMING,2024-12-31T15:00:00Z,OPEN",
            "OPEN,2025-01-03T14:59:59Z,OPEN",
            "OPEN,2025-01-03T15:00:00Z,CLOSED",
            "CLOSED,2025-01-02T00:00:00Z,CLOSED"
    })
    void matchesCurrentContestWithoutWritingStatus(String stored, String instant, String expected) throws Exception {
        // 상태 동기화 지연과 강제 마감을 모의하기 위해 투표가 있는 회차의 저장 상태와 조회 시각을 바꾼다.
        vote(1, 11, "2025-01-01 00:00:00");
        vote(1, 12, "2025-01-01 00:00:00");
        jdbc.update("UPDATE contest SET status=? WHERE contest_id=1", stored);
        when(clock.instant()).thenReturn(Instant.parse(instant));
        find(1, "").andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].contestStatus", contains(expected, expected)));
        verify(clock, times(1)).instant();
        mvc.perform(get("/api/contests/current").header("Authorization", bearer(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.status").value(expected));
        assertThat(jdbc.queryForObject("SELECT status FROM contest WHERE contest_id=1", String.class)).isEqualTo(stored);
    }

    @Test
    void addCancelAndRevoteReflectNewTimeAndEntryCounts() throws Exception {
        vote(1, 13, "2024-10-02 00:00:00");
        vote(2, 11, "2025-01-01 00:00:00");
        find(1, "").andExpect(jsonPath("$.result.content[*].entryId", contains(13)));
        mvc.perform(post(VOTE).header("Authorization", bearer(1))).andExpect(status().isOk());
        var first = result(find(1, ""));
        assertThat(first.path("totalElements").asLong()).isEqualTo(2);
        assertThat(first.at("/content/0/entryId").asLong()).isEqualTo(11);
        assertThat(first.at("/content/0/voteCount").asLong()).isEqualTo(2);
        checkEntry(true, 2);

        mvc.perform(delete(VOTE).header("Authorization", bearer(1))).andExpect(status().isOk());
        find(1, "").andExpect(jsonPath("$.result.content[*].entryId", contains(13)))
                .andExpect(jsonPath("$.result.totalElements").value(1));
        checkEntry(false, 1);
        mvc.perform(post(VOTE).header("Authorization", bearer(1))).andExpect(status().isOk());
        var again = result(find(1, ""));
        assertThat(again.at("/content/0/entryId").asLong()).isEqualTo(11);
        assertThat(Instant.parse(again.at("/content/0/votedAt").asText()))
                .isAfter(Instant.parse(first.at("/content/0/votedAt").asText()));
    }

    private void checkEntry(boolean voted, int count) throws Exception {
        mvc.perform(get("/api/contests/1/entries").header("Authorization", bearer(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.content[0].entryId").value(11))
                .andExpect(jsonPath("$.result.content[0].voted").value(voted))
                .andExpect(jsonPath("$.result.content[0].voteCount").value(count));
    }

    @Test
    void documentsAuthenticatedPageAndVoteSchema() throws Exception {
        var doc = mapper.readTree(mvc.perform(get("/api/v3/api-docs").with(httpBasic("swagger-test", "swagger-test")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
        var operation = doc.path("paths").path(PATH).path("get");
        assertThat(operation.at("/security/0").has("bearerAuth")).isTrue();
        assertThat(operation.has("requestBody")).isFalse();
        assertThat(operation.path("parameters").size()).isEqualTo(2);
        assertThat(operation.path("parameters").valueStream().map(p -> p.path("name").asText()))
                .containsExactlyInAnyOrder("page", "size");
        for (var param : operation.path("parameters")) {
            String name = param.path("name").asText();
            assertThat(param.path("schema").has("default")).isTrue();
            assertThat(param.path("schema").has("minimum")).isTrue();
            assertThat(param.at("/schema/default").asInt()).isEqualTo(name.equals("page") ? 0 : 10);
            assertThat(param.at("/schema/minimum").asInt()).isEqualTo(name.equals("page") ? 0 : 1);
            if (name.equals("size")) {
                assertThat(param.at("/schema/maximum").asInt()).isEqualTo(100);
            }
        }
        assertThat(operation.path("responses").propertyNames()).contains("200", "400", "401", "500");
        var schema = operation.at("/responses/200/content").iterator().next().path("schema");
        var wrapper = doc.at(schema.path("$ref").asText().substring(1));
        var page = doc.at(wrapper.at("/properties/result/$ref").asText().substring(1)).path("properties");
        assertThat(page.propertyNames()).containsExactlyInAnyOrder("content", "page", "size", "totalElements", "totalPages", "last");
        assertThat(page.at("/totalElements/format").asText()).isEqualTo("int64");
        var item = doc.at(page.at("/content/items/$ref").asText().substring(1)).path("properties");
        assertThat(item.propertyNames()).containsExactlyInAnyOrder(FIELDS);
        assertThat(item.at("/voteCount/format").asText()).isEqualTo("int64");
        assertThat(item.at("/votedAt/format").asText()).isEqualTo("date-time");
        assertThat(item.at("/category/enum").valueStream().map(JsonNode::asText))
                .containsExactlyInAnyOrder("SHOOTING", "EDITING");
        assertThat(item.at("/endDate/format").asText()).isEqualTo("date");
        assertThat(item.at("/startDate/format").asText()).isEqualTo("date");
        assertThat(item.at("/authorName/type").valueStream().map(JsonNode::asText)).contains("string", "null");
        assertThat(item.at("/contestStatus/enum").valueStream().map(JsonNode::asText))
                .containsExactlyInAnyOrder("UPCOMING", "OPEN", "CLOSED");
    }
}
