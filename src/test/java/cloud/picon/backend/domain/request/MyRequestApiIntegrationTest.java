package cloud.picon.backend.domain.request;

import cloud.picon.backend.global.jwt.JwtProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:my-request-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=MEMBER",
        "springdoc.api-docs.enabled=true",
        "app.swagger.username=swagger-test",
        "app.swagger.password=swagger-test"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Transactional
class MyRequestApiIntegrationTest {
    private static final String PATH = "/api/members/me/requests";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtProvider jwt;
    @MockitoSpyBean NamedParameterJdbcTemplate namedJdbc;

    @Test
    void classifiesEveryOwnedRequestAndCountsBothTabsBeforePagination() throws Exception {
        member(1);
        member(2);
        for (int id = 10; id <= 20; id++) {
            request(id, id == 20 ? 2 : 1, switch (id) {
                case 11, 12 -> "PROPOSED";
                case 13, 16, 17, 18 -> "RESERVED";
                case 19, 20 -> "CANCELLED";
                default -> "REQUESTED";
            });
        }
        reservation(14, 140, "confirmed");
        reservation(15, 150, "CANCELLED");
        reservation(16, 160, "COMPLETED");
        reservation(17, 170, "CONFIRMED");
        reservation(17, 171, "IN_PROGRESS");
        reservation(17, 172, "COMPLETED");
        reservation(17, 173, "OTHER");
        reservation(18, 180, "CONFIRMED");
        reservation(19, 190, "CONFIRMED");
        proposal(12, 120);
        proposal(12, 121);

        mvc.perform(get(PATH).header("Authorization", bearer(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.result.content[*].requestId", contains(19, 18, 17, 16, 15, 14, 13, 12, 11, 10)))
                .andExpect(jsonPath("$.result.content[*].displayStatus", contains("CANCELLED", "RESERVATION_CONFIRMED",
                        "RESERVATION_IN_PROGRESS", "COMPLETED", "PROPOSAL_RECEIVED", "UNKNOWN",
                        "UNKNOWN", "PROPOSAL_RECEIVED", "WAITING_FOR_PROPOSAL", "WAITING_FOR_PROPOSAL")))
                .andExpect(jsonPath("$.result.content[2].reservation.reservationId").value(171))
                .andExpect(jsonPath("$.result.content[2].reservation.expertId").value(171))
                .andExpect(jsonPath("$.result.content[2].reservation.expertNickname").value("Member 171"))
                .andExpect(jsonPath("$.result.content[2].reservation.reservationDate").value("2026-12-07"))
                .andExpect(jsonPath("$.result.content[2].reservation.reservationTime").value("14:00"))
                .andExpect(jsonPath("$.result.content[4].reservation").value(nullValue()))
                .andExpect(jsonPath("$.result.content[5].reservation").value(nullValue()))
                .andExpect(jsonPath("$.result.content[7].proposalCount").value(2))
                .andExpect(jsonPath("$.result.content[7].selectionDeadline").value(nullValue()))
                .andExpect(jsonPath("$.result.content[7].preferredTime").value(nullValue()))
                .andExpect(jsonPath("$.result.content[7].createdAt").value("2026-12-05T10:00:00Z"))
                .andExpect(jsonPath("$.result.totalElements").value(10))
                .andExpect(jsonPath("$.result.inProgressCount").value(8))
                .andExpect(jsonPath("$.result.completedCount").value(2));
        verify(namedJdbc, times(1)).query(anyString(), any(SqlParameterSource.class),
                any(ResultSetExtractor.class));

        mvc.perform(get(PATH).header("Authorization", bearer(1))
                        .param("status", "COMPLETED").param("size", "1").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].requestId", contains(16)))
                .andExpect(jsonPath("$.result.totalElements").value(2))
                .andExpect(jsonPath("$.result.totalPages").value(2))
                .andExpect(jsonPath("$.result.last").value(true))
                .andExpect(jsonPath("$.result.inProgressCount").value(8))
                .andExpect(jsonPath("$.result.completedCount").value(2));

        mvc.perform(get(PATH).header("Authorization", bearer(1))
                        .param("status", "IN_PROGRESS").param("size", "1").param("page", "8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content").isEmpty())
                .andExpect(jsonPath("$.result.totalElements").value(8))
                .andExpect(jsonPath("$.result.totalPages").value(8))
                .andExpect(jsonPath("$.result.last").value(true))
                .andExpect(jsonPath("$.result.completedCount").value(2));
    }

    @Test
    void mapsShootingDetailsAndFiltersBeforeTakingTheFirstPage() throws Exception {
        member(1);
        request(10, 1, "REQUESTED");
        request(11, 1, "CANCELLED");
        request(12, 1, "REQUESTED");
        jdbc.update("""
                INSERT INTO region (region_code, first_depth, second_depth)
                VALUES (93001, 'Fixture City', 'Fixture District')
                """);
        jdbc.update("""
                UPDATE `request`
                SET service_type = 'SHOOTING', region_code = 93001, preferred_date = '2026-12-10',
                    preferred_time = '09:30:00', location_detail = 'Studio', people_count = 3,
                    created_at = '2026-12-06 10:00:00'
                WHERE request_id = 10
                """);
        mvc.perform(get(PATH).header("Authorization", bearer(1))
                        .param("status", "IN_PROGRESS").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].requestId", contains(10)))
                .andExpect(jsonPath("$.result.content[0].serviceType").value("SHOOTING"))
                .andExpect(jsonPath("$.result.content[0].region").value("Fixture City Fixture District"))
                .andExpect(jsonPath("$.result.content[0].preferredDate").value("2026-12-10"))
                .andExpect(jsonPath("$.result.content[0].preferredTime").value("09:30"))
                .andExpect(jsonPath("$.result.content[0].locationDetail").value("Studio"))
                .andExpect(jsonPath("$.result.content[0].peopleCount").value(3));
        mvc.perform(get(PATH).header("Authorization", bearer(1))
                        .param("status", "IN_PROGRESS").param("size", "1").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].requestId", contains(12)))
                .andExpect(jsonPath("$.result.totalElements").value(2))
                .andExpect(jsonPath("$.result.last").value(true));
    }

    @Test
    void returnsAnEmptyPageForAnAuthenticatedMemberWithoutRequests() throws Exception {
        member(1);
        mvc.perform(get(PATH).header("Authorization", bearer(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content").isEmpty())
                .andExpect(jsonPath("$.result.page").value(0))
                .andExpect(jsonPath("$.result.size").value(10))
                .andExpect(jsonPath("$.result.inProgressCount").value(0))
                .andExpect(jsonPath("$.result.completedCount").value(0));
    }

    @Test
    void requiresValidAuthentication() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(get(PATH).header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @CsvSource({"status, all", "status, ''", "page, -1", "page, abc", "size, 0", "size, 101"})
    void rejectsInvalidParameters(String name, String value) throws Exception {
        member(1);
        mvc.perform(get(PATH).header("Authorization", bearer(1)).param(name, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @ParameterizedTest
    @CsvSource({
            "2026-12-05T14:59:59, 2026-12-05T23:59:59",
            "2026-12-05T15:00:00, 2026-12-06T00:00:00"
    })
    void returnsStoredUtcInstantAcrossKoreanMidnight(String utcDateTime, String koreanDateTime) throws Exception {
        member(1);
        request(10, 1, "REQUESTED");
        var stored = LocalDateTime.parse(utcDateTime);
        jdbc.update("UPDATE `request` SET created_at = ? WHERE request_id = ?", stored, 10);

        var response = mvc.perform(get(PATH).header("Authorization", bearer(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[0].createdAt").value(utcDateTime + "Z"))
                .andExpect(jsonPath("$.result.content[0].selectionDeadline").value(nullValue()))
                .andReturn().getResponse();
        var item = new JsonMapper().readTree(response.getContentAsByteArray()).at("/result/content/0");
        var createdAt = OffsetDateTime.parse(item.path("createdAt").asText());
        assertThat(createdAt.toInstant()).isEqualTo(stored.toInstant(ZoneOffset.UTC));
        assertThat(createdAt.atZoneSameInstant(ZoneId.of("Asia/Seoul")).toLocalDateTime())
                .isEqualTo(LocalDateTime.parse(koreanDateTime));
    }

    @Test
    void documentsRequestParametersAndResponseContract() throws Exception {
        var response = mvc.perform(get("/api/v3/api-docs").with(httpBasic("swagger-test", "swagger-test")))
                .andExpect(status().isOk()).andReturn().getResponse();
        JsonNode document = new JsonMapper().readTree(response.getContentAsByteArray());
        JsonNode operation = document.at("/paths/~1api~1members~1me~1requests/get");
        assertThat(operation.path("tags").valueStream().map(JsonNode::asText)).containsExactly("Requests");
        assertThat(operation.path("tags")).isEqualTo(document.at("/paths/~1api~1requests/post/tags"));
        assertThat(operation.at("/security/0/bearerAuth").isArray()).isTrue();
        assertThat(document.at("/components/securitySchemes/bearerAuth/scheme").asText()).isEqualTo("bearer");
        for (String code : new String[]{"200", "400", "401", "500"}) {
            assertThat(operation.path("responses").has(code)).isTrue();
        }

        var parameters = new HashMap<String, JsonNode>();
        for (JsonNode parameter : operation.path("parameters")) {
            assertThat(parameter.path("in").asText()).isEqualTo("query");
            assertThat(parameter.path("required").asBoolean()).isFalse();
            parameters.put(parameter.path("name").asText(), parameter.path("schema"));
        }
        assertThat(parameters.keySet()).containsExactlyInAnyOrder("status", "page", "size");
        assertThat(parameters.get("status").path("enum").valueStream().map(JsonNode::asText))
                .containsExactlyInAnyOrder("IN_PROGRESS", "COMPLETED");
        assertThat(parameters.get("page").path("default").asInt(-1)).isZero();
        assertThat(parameters.get("size").path("default").asInt()).isEqualTo(10);
        assertThat(parameters.get("size").path("minimum").asInt()).isEqualTo(1);
        assertThat(parameters.get("size").path("maximum").asInt()).isEqualTo(100);

        JsonNode schema = operation.at("/responses/200/content").iterator().next().path("schema");
        JsonNode result = resolveSchema(document, resolveSchema(document, schema).at("/properties/result"))
                .path("properties");
        assertThat(result.propertyNames()).containsExactlyInAnyOrder("content", "page", "size",
                "totalElements", "totalPages", "last", "inProgressCount", "completedCount");
        JsonNode item = resolveSchema(document, result.at("/content/items")).path("properties");
        assertThat(item.at("/displayStatus/enum").valueStream().map(JsonNode::asText))
                .containsExactlyInAnyOrder("WAITING_FOR_PROPOSAL", "PROPOSAL_RECEIVED", "RESERVATION_CONFIRMED",
                        "RESERVATION_IN_PROGRESS", "COMPLETED", "CANCELLED", "UNKNOWN");
        assertThat(item.at("/createdAt/type").asText()).isEqualTo("string");
        assertThat(item.at("/createdAt/format").asText()).isEqualTo("date-time");
        assertThat(item.at("/createdAt/example").asText()).isEqualTo("2026-12-05T10:00:00Z");
        JsonNode deadline = item.path("selectionDeadline");
        if (deadline.path("type").isArray()) {
            assertThat(deadline.path("type").valueStream().map(JsonNode::asText)).contains("null");
        } else {
            assertThat(deadline.path("nullable").asBoolean()).isTrue();
        }
    }

    private static JsonNode resolveSchema(JsonNode document, JsonNode schema) {
        String reference = schema.path("$ref").asText("");
        return reference.startsWith("#/") ? document.at(reference.substring(1)) : schema;
    }

    private void member(long id) {
        jdbc.update("""
                INSERT INTO member (member_id, nickname, created_at, updated_at)
                VALUES (?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, "Member " + id);
    }

    private void request(long id, long member, String status) {
        jdbc.update("""
                INSERT INTO `request` (request_id, member_id, title, service_type, status, created_at, updated_at)
                VALUES (?, ?, 'Test request', 'EDITING', ?, '2026-12-05 10:00:00', CURRENT_TIMESTAMP)
                """, id, member, status);
    }

    private void proposal(long request, long id) {
        member(id);
        jdbc.update("""
                INSERT INTO expert (member_id, avg_rating, review_count, created_at, updated_at)
                VALUES (?, 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id);
        jdbc.update("""
                INSERT INTO proposal (proposal_id, request_id, member_id, price, created_at, updated_at)
                VALUES (?, ?, ?, 10000, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, request, id);
    }

    private void reservation(long request, long id, String status) {
        proposal(request, id);
        jdbc.update("""
                INSERT INTO reservation (reservation_id, proposal_id, status, reservation_date, reservation_time,
                                         created_at, updated_at)
                VALUES (?, ?, ?, '2026-12-07', '14:00:00', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, id, status);
    }

    private String bearer(long member) {
        return "Bearer " + jwt.createAccessToken(member);
    }
}
