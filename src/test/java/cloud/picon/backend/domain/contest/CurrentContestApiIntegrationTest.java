package cloud.picon.backend.domain.contest;

import cloud.picon.backend.domain.contest.entity.Contest;
import cloud.picon.backend.domain.contest.entity.ContestStatus;
import cloud.picon.backend.domain.contest.repository.ContestRepository;
import cloud.picon.backend.domain.contest.service.ContestStatusTransitionService;
import cloud.picon.backend.global.jwt.JwtProvider;
import cloud.picon.backend.global.s3.S3ImageUrlProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

import static cloud.picon.backend.domain.contest.entity.ContestStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:current-contest;MODE=MySQL;NON_KEYWORDS=MEMBER",
        "springdoc.api-docs.enabled=true",
        "app.swagger.username=swagger-test",
        "app.swagger.password=swagger-test"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Transactional
class CurrentContestApiIntegrationTest {
    private static final String PATH = "/api/contests/current";

    @MockitoBean Clock clock;
    @Autowired MockMvc mvc;
    @Autowired JwtProvider jwt;
    @Autowired ContestRepository contests;
    @Autowired ContestStatusTransitionService transitions;
    @MockitoBean S3ImageUrlProvider images;

    @BeforeEach
    void beforeStart() {
        when(clock.instant()).thenReturn(Instant.parse("2019-12-31T14:59:59Z"));
    }

    @Test
    void activeOpenWinsOverNewerClosedAndFutureRounds() throws Exception {
        when(clock.instant()).thenReturn(Instant.parse("2020-01-02T00:00:00Z"));
        var open = save(OPEN, 1, "contest/banner.jpg");
        save(CLOSED, 2, "other.jpg");
        save(UPCOMING, 3, null);
        when(images.getImageUrl("contest/banner.jpg")).thenReturn("https://example.invalid/banner");

        current().andExpect(jsonPath("$.result.contestId").value(open.getId()))
                .andExpect(jsonPath("$.result.title").value("Winter"))
                .andExpect(jsonPath("$.result.description").value("Snow"))
                .andExpect(jsonPath("$.result.startDate").value("2020-01-01"))
                .andExpect(jsonPath("$.result.endDate").value("2020-01-11"))
                .andExpect(jsonPath("$.result.status").value("OPEN"))
                .andExpect(jsonPath("$.result.thumbnailUrl").value("https://example.invalid/banner"))
                .andExpect(jsonPath("$.result.thumbnailKey").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.result.content").doesNotHaveJsonPath());
        verify(images).getImageUrl("contest/banner.jpg");
        verifyNoMoreInteractions(images);
    }

    @Test
    void latestOpenBreaksTiesByHighestId() throws Exception {
        when(clock.instant()).thenReturn(Instant.parse("2020-01-03T00:00:00Z"));
        save(OPEN, 3, null);
        var selected = save(OPEN, 3, null);
        save(OPEN, 1, null);
        current().andExpect(jsonPath("$.result.contestId").value(selected.getId()))
                .andExpect(jsonPath("$.result.thumbnailUrl").hasJsonPath())
                .andExpect(jsonPath("$.result.thumbnailUrl").value(nullValue()));
        verifyNoInteractions(images);
    }

    @Test
    void fallbackUsesLatestDateAndIdAcrossStatuses() throws Exception {
        save(UPCOMING, 4, null);
        var selected = save(CLOSED, 4, "   ");
        save(UPCOMING, 2, null);
        current().andExpect(jsonPath("$.result.contestId").value(selected.getId()))
                .andExpect(jsonPath("$.result.status").value("CLOSED"))
                .andExpect(jsonPath("$.result.thumbnailUrl").value(nullValue()));
        verifyNoInteractions(images);
    }

    @Test
    void returnsUpcomingWhenOnlyUpcomingExists() throws Exception {
        save(UPCOMING, 1, null);
        var latest = save(UPCOMING, 5, null);
        current().andExpect(jsonPath("$.result.contestId").value(latest.getId())).andExpect(jsonPath("$.result.status").value("UPCOMING"));
    }

    @Test
    void switchesAtMidnightEvenBeforeSchedulerRuns() throws Exception {
        var first = save(OPEN, 1, null);
        var next = save(UPCOMING, 12, null);
        save(OPEN, 20, null);
        when(clock.instant()).thenReturn(Instant.parse("2020-01-11T14:59:59.999999999Z"),
                Instant.parse("2020-01-11T15:00:00Z"));
        current().andExpect(jsonPath("$.result.contestId").value(first.getId()))
                .andExpect(jsonPath("$.result.status").value("OPEN"));
        current().andExpect(jsonPath("$.result.contestId").value(next.getId()))
                .andExpect(jsonPath("$.result.status").value("OPEN"));
    }

    @Test
    void staleOpenDoesNotOverrideFallbackOrDates() throws Exception {
        save(OPEN, 1, null);
        current().andExpect(jsonPath("$.result.status").value("UPCOMING"));
        when(clock.instant()).thenReturn(Instant.parse("2020-01-11T15:00:00Z"));
        current().andExpect(jsonPath("$.result.status").value("CLOSED"));
        var future = save(UPCOMING, 20, null);
        current().andExpect(jsonPath("$.result.contestId").value(future.getId()));
    }

    @Test
    void recoversMissedTransitionsInOnePassAndOnlyUpdatesChangedRows() {
        when(clock.instant()).thenReturn(Instant.parse("2020-01-14T15:00:00Z"));
        var missed = save(UPCOMING, 1, null);
        var expired = save(OPEN, 4, null);
        var current = save(UPCOMING, 5, null);
        var today = LocalDate.of(2020, 1, 15);
        var single = contests.save(new Contest("Day", "Snow", today, today, null, UPCOMING));
        var closed = save(CLOSED, 15, null);
        var future = save(UPCOMING, 16, null);
        var early = save(OPEN, 17, null);
        contests.flush();

        assertThat(transitions.synchronize()).isEqualTo(4);
        assertThat(reload(missed).getStatus()).isEqualTo(CLOSED);
        assertThat(reload(expired).getStatus()).isEqualTo(CLOSED);
        assertThat(reload(current).getStatus()).isEqualTo(OPEN);
        assertThat(reload(single).getStatus()).isEqualTo(OPEN);
        assertThat(reload(closed).getStatus()).isEqualTo(CLOSED);
        assertThat(reload(future).getStatus()).isEqualTo(UPCOMING);
        assertThat(reload(early).getStatus()).isEqualTo(OPEN);

        when(clock.instant()).thenReturn(Instant.parse("2020-01-15T14:59:59Z"));
        assertThat(transitions.synchronize()).isZero();
        assertThat(reload(single).getUpdatedAt()).isEqualTo("2020-01-14T15:00:00");
        when(clock.instant()).thenReturn(Instant.parse("2020-01-15T15:00:00Z"));
        assertThat(transitions.synchronize()).isEqualTo(3);
        assertThat(reload(single).getStatus()).isEqualTo(CLOSED);
        assertThat(reload(future).getStatus()).isEqualTo(OPEN);
    }

    private Contest reload(Contest contest) {
        return contests.findById(contest.getId()).orElseThrow();
    }

    @Test
    void noRoundsOmitsResult() throws Exception {
        current().andExpect(jsonPath("$.result").doesNotHaveJsonPath());
        verifyNoInteractions(images);
    }

    @Test
    void requiresAuthentication() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.result").doesNotHaveJsonPath());
        mvc.perform(get(PATH).header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized());
    }

    @Test
    void documentsSingleRoundAndBearerAuth() throws Exception {
        var response = mvc.perform(get("/api/v3/api-docs").with(httpBasic("swagger-test", "swagger-test")))
                .andExpect(status().isOk()).andReturn().getResponse();
        var doc = new JsonMapper().readTree(response.getContentAsByteArray());
        var operation = doc.path("paths").path(PATH).path("get");
        assertThat(operation.path("description").asString()).contains("KST", "CLOSED", "다음 날 00:00");
        assertThat(operation.path("security").toString()).contains("bearerAuth");
        assertThat(operation.path("parameters").size()).isZero();
        assertThat(operation.has("requestBody")).isFalse();
        var responses = operation.path("responses");
        assertThat(responses.path("401").toString()).contains("UNAUTHORIZED");
        assertThat(responses.path("500").toString()).contains("INTERNAL_ERROR");
        var success = responses.path("200");
        assertThat(success.toString()).contains("result", "생략");
        String ref = success.path("content").propertyStream().findFirst().orElseThrow().getValue()
                .path("schema").path("$ref").asString();
        var result = doc.at(ref.substring(1)).at("/properties/result");
        assertThat(result.path("$ref").asString()).endsWith("/CurrentContestResponse");
        var fields = doc.at("/components/schemas/CurrentContestResponse/properties");
        assertThat(fields.propertyNames()).containsExactlyInAnyOrder("contestId", "title", "description",
                "startDate", "endDate", "thumbnailUrl", "status");
        assertThat(fields.path("thumbnailUrl").path("type").toString()).contains("string", "null");
    }

    private ResultActions current() throws Exception {
        return mvc.perform(get(PATH).header("Authorization", "Bearer " + jwt.createAccessToken(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("OK"));
    }

    private Contest save(ContestStatus status, int day, String key) {
        LocalDate start = LocalDate.of(2020, 1, day);
        return contests.save(new Contest("Winter", "Snow", start, start.plusDays(10), key, status));
    }
}
