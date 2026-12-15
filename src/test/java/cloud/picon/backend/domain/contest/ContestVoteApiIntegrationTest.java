package cloud.picon.backend.domain.contest;

import cloud.picon.backend.domain.contest.entity.*;
import cloud.picon.backend.domain.contest.service.ContestStatusTransitionService;
import cloud.picon.backend.domain.contest.service.ContestVoteService;
import cloud.picon.backend.domain.expert.entity.Expert;
import cloud.picon.backend.domain.member.entity.Member;
import cloud.picon.backend.global.jwt.JwtProvider;
import cloud.picon.backend.global.s3.S3ImageUrlProvider;
import jakarta.persistence.EntityManager;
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
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:contest-vote;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=MEMBER",
        "springdoc.api-docs.enabled=true",
        "app.swagger.username=swagger-test",
        "app.swagger.password=swagger-test"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class ContestVoteApiIntegrationTest {
    private static final String PATH = "/api/contest-entries/{entryId}/vote";
    private static final AtomicLong KAKAO_ID = new AtomicLong(109000);
    @MockitoBean Clock clock;
    @Autowired MockMvc mvc;
    @Autowired JwtProvider jwt;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;
    @Autowired ContestStatusTransitionService transitions;
    @Autowired ContestVoteService voting;
    @MockitoBean S3ImageUrlProvider images;
    private long contestId, entryId, secondId, author, voter, other;

    // 각 요청은 독립된 트랜잭션에서 커밋되므로 테스트마다 새 회차와 회원을 준비한다.
    @BeforeEach
    void setup() {
        at("2020-01-05T00:00:00Z");
        tx.executeWithoutResult(ignored -> {
            var start = LocalDate.of(2020, 1, 1);
            var contest = new Contest("Winter", "Snow", start, start.plusDays(10), null, ContestStatus.OPEN);
            em.persist(contest);
            contestId = contest.getId();
            voter = member();
            other = member();
            entryId = entry(contest);
            author = jdbc.queryForObject("SELECT expert_id FROM contest_entry WHERE entry_id=?", Long.class, entryId);
            secondId = entry(contest);
        });
    }

    @Test
    void voteCancelAndRevoteAreCommittedWithoutResult() throws Exception {
        ok(request(true, entryId, voter));
        long original = voteId();
        ok(request(false, entryId, voter));
        assertThat(count(entryId, voter)).isZero();
        ok(request(true, entryId, voter));
        assertThat(voteId()).isNotEqualTo(original);
        assertThat(total()).isOne();
    }

    @Test
    void duplicateVoteReturnsConflictAndPreservesOriginalVote() throws Exception {
        ok(request(true, entryId, voter));
        long original = voteId();
        request(true, entryId, voter).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_VOTED"))
                .andExpect(jsonPath("$.result").doesNotHaveJsonPath());
        assertThat(voteId()).isEqualTo(original);
        assertThat(total()).isOne();
    }

    @Test
    void preservesOtherVotesAndOtherEntries() throws Exception {
        ok(request(true, entryId, voter));
        ok(request(true, secondId, voter));
        ok(request(true, entryId, other));
        assertThat(total()).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM contest_vote WHERE entry_id=?", Long.class, entryId))
                .isEqualTo(2);
        ok(request(false, entryId, voter));
        ok(request(false, entryId, voter));
        assertThat(count(entryId, other)).isOne();
        assertThat(count(secondId, voter)).isOne();
        assertThat(total()).isEqualTo(2);
    }

    @Test
    void ownershipStaysIndependentOfVotingAndCancellation() throws Exception {
        authorCards(false);
        forbidden(request(true, entryId, author));
        ok(request(true, secondId, author));
        authorCards(true);
        ok(request(false, secondId, author));
        authorCards(false);
    }

    private void authorCards(boolean voted) throws Exception {
        int votes = voted ? 1 : 0;
        mvc.perform(get("/api/contests/{contestId}/entries", contestId).header("Authorization", bearer(author)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.totalVoteCount").value(votes))
                .andExpect(jsonPath("$.result.content[0].entryId").value(secondId))
                .andExpect(jsonPath("$.result.content[0].isMine").value(false))
                .andExpect(jsonPath("$.result.content[0].voted").value(voted))
                .andExpect(jsonPath("$.result.content[0].voteCount").value(votes))
                .andExpect(jsonPath("$.result.content[1].entryId").value(entryId))
                .andExpect(jsonPath("$.result.content[1].isMine").value(true))
                .andExpect(jsonPath("$.result.content[1].voted").value(false))
                .andExpect(jsonPath("$.result.content[1].voteCount").value(0));
    }

    @Test
    void rejectsOwnEntry() throws Exception {
        forbidden(request(true, entryId, author));
        assertThat(total()).isZero();
    }

    @ParameterizedTest
    @EnumSource(value = ContestStatus.class, names = {"UPCOMING", "CLOSED"})
    void nonOpenProtectsExistingVoteButAllowsMissingCancellation(ContestStatus state) throws Exception {
        ok(request(true, entryId, voter));
        changeStatus(state);
        if (state == ContestStatus.UPCOMING) {
            at("2019-12-31T14:59:59Z");
        }
        forbidden(request(true, entryId, voter));
        forbidden(request(true, entryId, other));
        ok(request(false, entryId, other));
        forbidden(request(false, entryId, voter));
        assertThat(count(entryId, voter)).isOne();
        assertThat(total()).isOne();
    }

    @Test
    void validatesEntryIdAndAuthenticationForBothMethods() throws Exception {
        for (boolean add : List.of(true, false)) {
            request(add, Long.MAX_VALUE, voter).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ENTRY_NOT_FOUND"));
            mvc.perform((add ? post(PATH, "bad") : delete(PATH, "bad")).header("Authorization", bearer(voter)))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
            mvc.perform(add ? post(PATH, entryId) : delete(PATH, entryId))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
            mvc.perform((add ? post(PATH, entryId) : delete(PATH, entryId)).header("Authorization", "Bearer invalid"))
                    .andExpect(status().isUnauthorized());
        }
        assertThat(total()).isZero();
    }

    @Test
    void concurrentAddsCommitExactlyOneVote() throws Exception {
        var results = race(() -> code(true), () -> code(true));
        assertThat(results).containsExactlyInAnyOrder(200, 409);
        assertThat(count(entryId, voter)).isOne();
        assertThat(total()).isOne();
    }

    @Test
    void concurrentDeletesAreIdempotent() throws Exception {
        ok(request(true, entryId, voter));
        ok(request(true, entryId, other));
        assertThat(race(() -> code(false), () -> code(false))).containsExactly(200, 200);
        assertThat(count(entryId, voter)).isZero();
        assertThat(count(entryId, other)).isOne();
        assertThat(total()).isOne();
    }

    @Test
    void concurrentRevoteAndCancelHaveSerializableOutcome() throws Exception {
        ok(request(true, entryId, voter));
        ok(request(true, entryId, other));
        var results = race(() -> code(true), () -> code(false));
        assertThat(results.get(0)).isIn(200, 409);
        assertThat(results.get(1)).isEqualTo(200);
        long remaining = results.get(0) == 200 ? 1 : 0;
        assertThat(count(entryId, voter)).isEqualTo(remaining);
        assertThat(count(entryId, other)).isOne();
        assertThat(total()).isEqualTo(remaining + 1);
    }

    @Test
    void concurrentClosingAndVotingRespectCommittedStatus() throws Exception {
        var results = race(() -> code(true), () -> changeStatus(ContestStatus.CLOSED));
        assertThat(results.get(0)).isIn(200, 403);
        assertThat(results.get(1)).isOne();
        assertThat(total()).isEqualTo(results.get(0) == 200 ? 1 : 0);
        forbidden(request(true, secondId, voter));
    }

    @Test
    void acceptsOnlyFromStartThroughLastInstantAndPreservesVotesAfterClosing() throws Exception {
        jdbc.update("UPDATE contest SET start_date=?, end_date=? WHERE contest_id=?",
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 15), contestId);
        when(images.getImageUrl("contest/snow.jpg")).thenReturn("https://example.invalid/snow.jpg");
        at("2026-11-30T14:59:59.999999999Z");
        forbidden(request(true, entryId, voter));
        changeStatus(ContestStatus.UPCOMING);
        current("UPCOMING");
        cards(0, false);
        at("2026-11-30T15:00:00Z");
        current("OPEN");
        cards(0, false);
        ok(request(true, entryId, voter));
        cards(1, true);
        ok(request(false, entryId, voter));
        cards(0, false);
        at("2026-12-14T15:00:00Z");
        ok(request(true, entryId, voter));
        at("2026-12-15T14:59:59.999Z");
        ok(request(false, entryId, voter));
        transitions.synchronize();
        assertThat(storedStatus()).isEqualTo("OPEN");
        at("2026-12-15T14:59:59.999999999Z");
        ok(request(true, entryId, voter));
        cards(1, true);

        at("2026-12-15T15:00:00Z");
        current("CLOSED");
        forbidden(request(true, entryId, other));
        forbidden(request(true, entryId, voter));
        forbidden(request(false, entryId, voter))
                .andExpect(jsonPath("$.message").value("투표를 취소할 수 없습니다."));
        ok(request(false, entryId, other));
        cards(1, true);
        transitions.synchronize();
        assertThat(storedStatus()).isEqualTo("CLOSED");
        cards(1, true);
    }

    private void current(String status) throws Exception {
        mvc.perform(get("/api/contests/current").header("Authorization", bearer(voter)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.contestId").value(contestId))
                .andExpect(jsonPath("$.result.status").value(status));
    }

    private void cards(int votes, boolean voted) throws Exception {
        mvc.perform(get("/api/contests/{contestId}/entries", contestId).header("Authorization", bearer(voter)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.totalElements").value(2))
                .andExpect(jsonPath("$.result.totalVoteCount").value(votes))
                .andExpect(jsonPath("$.result.content[?(@.entryId == " + entryId + ")].voteCount")
                        .value(org.hamcrest.Matchers.contains(votes)))
                .andExpect(jsonPath("$.result.content[?(@.entryId == " + entryId + ")].voted")
                        .value(org.hamcrest.Matchers.contains(voted)))
                .andExpect(jsonPath("$.result.content[0].imageUrl").value("https://example.invalid/snow.jpg"));
    }

    private String storedStatus() {
        return jdbc.queryForObject("SELECT status FROM contest WHERE contest_id=?", String.class, contestId);
    }

    @Test
    void concurrentSynchronizationsChangeEachRoundOnce() throws Exception {
        changeStatus(ContestStatus.UPCOMING);
        transitions.synchronize();
        changeStatus(ContestStatus.UPCOMING);
        assertThat(race(transitions::synchronize, transitions::synchronize)).containsExactlyInAnyOrder(0, 1);
        assertThat(storedStatus()).isEqualTo("OPEN");
    }

    @Test
    void closingAndRequestsPreserveTheExistingVote() throws Exception {
        ok(request(true, entryId, voter));
        at("2020-01-11T15:00:00Z");
        changeStatus(ContestStatus.UPCOMING);
        forbidden(request(true, secondId, voter));
        assertThat(race(transitions::synchronize, () -> code(false)).get(1)).isEqualTo(403);
        assertThat(storedStatus()).isEqualTo("CLOSED");
        changeStatus(ContestStatus.OPEN);
        assertThat(race(transitions::synchronize, () -> code(true)).get(1)).isEqualTo(403);
        assertThat(storedStatus()).isEqualTo("CLOSED");
        assertThat(total()).isOne();
    }

    @Test
    void crossingMidnightWhileWaitingForContestLockRejectsVote() throws Exception {
        at("2020-01-11T14:59:59.999Z");
        try (var executor = Executors.newSingleThreadExecutor()) {
            var pending = tx.execute(ignored -> {
                jdbc.queryForObject("SELECT contest_id FROM contest WHERE contest_id=? FOR UPDATE",
                        Long.class, contestId);
                var result = executor.submit(() -> code(true));
                // Move the clock only when the second connection is waiting on our contest row.
                boolean mysql = this instanceof MySqlContestVoteApiIntegrationTest;
                var waiting = mysql
                        ? "SELECT COUNT(*) FROM information_schema.processlist WHERE id <> CONNECTION_ID() "
                            + "AND info LIKE '%from contest %' AND info LIKE '%for share%'"
                        : "SELECT COUNT(*) FROM information_schema.sessions WHERE blocker_id IS NOT NULL";
                org.awaitility.Awaitility.await().atMost(5, TimeUnit.SECONDS)
                        .until(() -> jdbc.queryForObject(waiting, Integer.class) > 0);
                at("2020-01-11T15:00:00Z");
                return result;
            });
            assertThat(pending.get(10, TimeUnit.SECONDS)).isEqualTo(403);
            assertThat(total()).isZero();
        }
    }

    @Test
    void validationBeforeMidnightAllowsCommitAfterMidnight() {
        at("2020-01-11T14:59:59.999Z");
        tx.executeWithoutResult(ignored -> {
            voting.add(entryId, voter);
            at("2020-01-11T15:00:00Z");
        });
        assertThat(count(entryId, voter)).isOne();
    }

    @Test
    void concurrentDifferentMembersBothVote() throws Exception {
        assertThat(race(() -> code(true), () -> request(true, entryId, other)
                .andReturn().getResponse().getStatus())).containsExactly(200, 200);
        assertThat(total()).isEqualTo(2);
    }

    @Test
    void documentsPathJwtAndErrorContracts() throws Exception {
        var response = mvc.perform(get("/api/v3/api-docs").with(httpBasic("swagger-test", "swagger-test")))
                .andExpect(status().isOk()).andReturn().getResponse();
        var path = new JsonMapper().readTree(response.getContentAsByteArray()).path("paths").path(PATH);
        for (String method : List.of("post", "delete")) {
            var op = path.path(method);
            assertThat(op.path("description").asString()).contains("KST", "CLOSED", "다음 날 00:00");
            assertThat(op.at("/security/0/bearerAuth").isArray()).isTrue();
            assertThat(op.path("parameters").size()).isOne();
            assertThat(op.at("/parameters/0/name").asString()).isEqualTo("entryId");
            assertThat(op.at("/parameters/0/in").asString()).isEqualTo("path");
            assertThat(op.has("requestBody")).isFalse();
            var responses = op.path("responses");
            assertThat(responses.path("200").toString()).contains("OK").doesNotContain("result");
            assertThat(responses.path("400").toString()).contains("INVALID_REQUEST");
            assertThat(responses.path("401").toString()).contains("UNAUTHORIZED");
            assertThat(responses.path("403").toString()).contains("VOTE_NOT_ALLOWED");
            assertThat(responses.path("404").toString()).contains("ENTRY_NOT_FOUND");
            assertThat(responses.path("500").toString()).contains("INTERNAL_ERROR");
            assertThat(responses.has("409")).isEqualTo(method.equals("post"));
        }
        assertThat(path.at("/post/responses/409").toString()).contains("ALREADY_VOTED");
    }

    private List<Integer> race(Callable<Integer> first, Callable<Integer> second) throws Exception {
        var gate = new CyclicBarrier(2);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var a = executor.submit(() -> {
                gate.await(10, TimeUnit.SECONDS);
                return first.call();
            });
            var b = executor.submit(() -> {
                gate.await(10, TimeUnit.SECONDS);
                return second.call();
            });
            return List.of(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }

    private void at(String instant) {
        when(clock.instant()).thenReturn(Instant.parse(instant));
    }

    private int code(boolean add) throws Exception {
        return request(add, entryId, voter).andReturn().getResponse().getStatus();
    }

    private String bearer(long memberId) {
        return "Bearer " + jwt.createAccessToken(memberId);
    }

    private ResultActions request(boolean add, long id, long memberId) throws Exception {
        return mvc.perform((add ? post(PATH, id) : delete(PATH, id)).header("Authorization", bearer(memberId)));
    }

    private void ok(ResultActions result) throws Exception {
        result.andExpect(status().isOk()).andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.message").value("요청에 성공했습니다."))
                .andExpect(jsonPath("$.result").doesNotHaveJsonPath());
    }

    private ResultActions forbidden(ResultActions result) throws Exception {
        return result.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("VOTE_NOT_ALLOWED"));
    }

    private long member() {
        var member = Member.createKakaoMember(KAKAO_ID.incrementAndGet());
        em.persist(member);
        return member.getId();
    }

    private long entry(Contest contest) {
        long id = member();
        jdbc.update("INSERT INTO expert (member_id, created_at, updated_at) VALUES (?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", id);
        var entry = new ContestEntry(contest, em.getReference(Expert.class, id),
                ContestCategory.SHOOTING, "Snow", "contest/snow.jpg", null);
        em.persist(entry);
        em.flush();
        return entry.getId();
    }

    private int changeStatus(ContestStatus state) {
        return jdbc.update("UPDATE contest SET status=? WHERE contest_id=?", state.name(), contestId);
    }

    private long voteId() {
        return jdbc.queryForObject("SELECT vote_id FROM contest_vote WHERE entry_id=? AND member_id=?",
                Long.class, entryId, voter);
    }

    private long count(long id, long memberId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM contest_vote WHERE entry_id=? AND member_id=?",
                Long.class, id, memberId);
    }

    private long total() {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM contest_vote v JOIN contest_entry e ON v.entry_id=e.entry_id
                WHERE e.contest_id=?
                """, Long.class, contestId);
    }
}
