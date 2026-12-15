package cloud.picon.backend.domain.contest;

import cloud.picon.backend.domain.contest.entity.*;
import cloud.picon.backend.domain.expert.entity.Expert;
import cloud.picon.backend.domain.member.entity.Member;
import cloud.picon.backend.global.jwt.JwtProvider;
import cloud.picon.backend.global.s3.S3ImageUrlProvider;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;

import static cloud.picon.backend.domain.contest.entity.ContestCategory.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:contest-entries;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=MEMBER",
        "springdoc.api-docs.enabled=true",
        "app.swagger.username=swagger-test",
        "app.swagger.password=swagger-test"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Transactional
class ContestEntryListApiIntegrationTest {
    private static final String PATH = "/api/contests/{contestId}/entries";
    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtProvider jwt;
    @MockitoBean S3ImageUrlProvider images;

    private Contest contest;
    private Member me;
    private long kakaoId = 107000L;

    @BeforeEach
    void setup() {
        contest = round();
        me = member();
        when(images.getImageUrl(anyString())).thenAnswer(call -> "https://example.invalid/" + call.getArgument(0));
    }

    @Test
    void ownershipDependsOnViewerEvenWithIdenticalNames() throws Exception {
        var mine = entry(contest, SHOOTING, "Same", 1);
        var theirs = entry(contest, EDITING, "Same", 2);
        var owner = mine.getExpert().getId();
        var other = theirs.getExpert().getId();

        listAs(owner)
                .andExpect(jsonPath("$.result.content[*].authorName", contains("Author Same", "Author Same")))
                .andExpect(jsonPath("$.result.content[0].entryId").value(theirs.getId()))
                .andExpect(jsonPath("$.result.content[1].entryId").value(mine.getId()))
                .andExpect(jsonPath("$.result.content[*].isMine", contains(false, true)))
                .andExpect(jsonPath("$.result.content[*].voted", contains(false, false)))
                .andExpect(jsonPath("$.result.content[0].isMine").isBoolean())
                .andExpect(jsonPath("$.result.content[1].isMine").isBoolean())
                .andExpect(jsonPath("$.result.content[*].mine").doesNotHaveJsonPath());
        listAs(other).andExpect(jsonPath("$.result.content[*].isMine", contains(true, false)));
        list("").andExpect(jsonPath("$.result.content[*].isMine", contains(false, false)));
    }

    @Test
    void ownershipSurvivesMissingNicknameAndRoundStatusChanges() throws Exception {
        var owner = entry(contest, EDITING, "Anonymous", 1).getExpert().getId();
        jdbc.update("UPDATE member SET nickname = NULL WHERE member_id = ?", owner);
        for (var state : ContestStatus.values()) {
            jdbc.update("UPDATE contest SET status = ? WHERE contest_id = ?", state.name(), contest.getId());
            listAs(owner)
                    .andExpect(jsonPath("$.result.content[0].authorName").hasJsonPath())
                    .andExpect(jsonPath("$.result.content[0].authorName").value(org.hamcrest.Matchers.nullValue()))
                    .andExpect(jsonPath("$.result.content[0].isMine").value(true));
            list("").andExpect(jsonPath("$.result.content[0].isMine").value(false));
        }
    }

    private ResultActions listAs(long memberId) throws Exception {
        return mvc.perform(get(PATH, contest.getId())
                        .header("Authorization", "Bearer " + jwt.createAccessToken(memberId)))
                .andExpect(status().isOk());
    }

    @Test
    void filtersCardsButCountsVotesAcrossBothCategoriesOnlyInThisRound() throws Exception {
        var a = entry(contest, SHOOTING, "A", 1);
        var b = entry(contest, SHOOTING, "B", 2);
        var c = entry(contest, EDITING, "C", 3);
        vote(a, me);
        vote(a, member());
        vote(b, member());
        vote(c, me);
        vote(entry(round(), SHOOTING, "Other", 1), me);

        list("?category=SHOOTING")
                .andExpect(jsonPath("$.result.totalVoteCount").value(4))
                .andExpect(jsonPath("$.result.totalElements").value(2))
                .andExpect(jsonPath("$.result.content[*].title", contains("A", "B")))
                .andExpect(jsonPath("$.result.content[*].voteCount", contains(2, 1)))
                .andExpect(jsonPath("$.result.content[*].voted", contains(true, false)))
                .andExpect(jsonPath("$.result.content[*].isMine", contains(false, false)))
                .andExpect(jsonPath("$.result.content[0].entryId").value(a.getId()))
                .andExpect(jsonPath("$.result.content[0].authorName").value("Author A"))
                .andExpect(jsonPath("$.result.content[0].imageUrl").value("https://example.invalid/contest/A.jpg"))
                .andExpect(jsonPath("$.result.content[0].imageKey").doesNotHaveJsonPath());
        list("?category=EDITING")
                .andExpect(jsonPath("$.result.totalVoteCount").value(4))
                .andExpect(jsonPath("$.result.content[*].title", contains("C")));
        list("").andExpect(jsonPath("$.result.page").value(0))
                .andExpect(jsonPath("$.result.size").value(10))
                .andExpect(jsonPath("$.result.content[*].title", contains("A", "C", "B")));
    }

    @Test
    void sortsBeforePagingAndKeepsZeroVoteEntries() throws Exception {
        var first = entry(contest, SHOOTING, "Winner", 1);
        entry(contest, EDITING, "Older", 2);
        entry(contest, SHOOTING, "Newer", 3);
        vote(first, me);
        list("?sort=POPULAR&size=1")
                .andExpect(jsonPath("$.result.content[*].title", contains("Winner")))
                .andExpect(jsonPath("$.result.totalPages").value(3))
                .andExpect(jsonPath("$.result.last").value(false));
        verify(images, times(1)).getImageUrl(anyString());
        list("?page=1&size=1").andExpect(jsonPath("$.result.content[*].title", contains("Newer")))
                .andExpect(jsonPath("$.result.content[0].voted").value(false))
                .andExpect(jsonPath("$.result.content[0].voteCount").value(0));
        list("?page=2&size=1").andExpect(jsonPath("$.result.content[*].title", contains("Older")))
                .andExpect(jsonPath("$.result.last").value(true));
        list("?page=3&size=1").andExpect(jsonPath("$.result.content").isEmpty())
                .andExpect(jsonPath("$.result.totalElements").value(3))
                .andExpect(jsonPath("$.result.totalVoteCount").value(1));
    }

    @Test
    void nameAndRecentUseDescendingIdForTies() throws Exception {
        var a = entry(contest, SHOOTING, "Alpha", 3);
        var b = entry(contest, EDITING, "Alpha", 1);
        var c = entry(contest, SHOOTING, "Zulu", 3);
        list("?sort=NAME&size=1").andExpect(jsonPath("$.result.content[0].entryId").value(b.getId()));
        list("?sort=NAME&size=1&page=1").andExpect(jsonPath("$.result.content[0].entryId").value(a.getId()));
        list("?sort=RECENT").andExpect(jsonPath("$.result.content[0].entryId").value(c.getId()))
                .andExpect(jsonPath("$.result.content[1].entryId").value(a.getId()))
                .andExpect(jsonPath("$.result.content[2].entryId").value(b.getId()));
    }

    @Test
    void emptyRoundAndEmptyCategoryPreserveTotals() throws Exception {
        list("").andExpect(jsonPath("$.result.content").isEmpty())
                .andExpect(jsonPath("$.result.totalVoteCount").value(0));
        vote(entry(contest, EDITING, "Only", 1), me);
        list("?category=SHOOTING").andExpect(jsonPath("$.result.content").isEmpty())
                .andExpect(jsonPath("$.result.totalElements").value(0))
                .andExpect(jsonPath("$.result.totalPages").value(0))
                .andExpect(jsonPath("$.result.last").value(true))
                .andExpect(jsonPath("$.result.totalVoteCount").value(1));
        verifyNoInteractions(images);
    }

    @Test
    void rejectsMissingContestAndInvalidParameters() throws Exception {
        mvc.perform(get(PATH, 999999).header("Authorization", bearer()))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("CONTEST_NOT_FOUND"));
        for (String query : new String[]{"category=OTHER", "sort=LATEST", "page=-1", "size=0", "size=101", "page=a"}) {
            mvc.perform(get(PATH + "?" + query, contest.getId()).header("Authorization", bearer()))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }
        mvc.perform(get(PATH, "bad").header("Authorization", bearer())).andExpect(status().isBadRequest());
    }

    @Test
    void requiresJwt() throws Exception {
        mvc.perform(get(PATH, contest.getId())).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get(PATH, contest.getId()).header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void documentsFiltersAndCardContract() throws Exception {
        var response = mvc.perform(get("/api/v3/api-docs").with(httpBasic("swagger-test", "swagger-test")))
                .andExpect(status().isOk()).andReturn().getResponse();
        var doc = new JsonMapper().readTree(response.getContentAsByteArray());
        var op = doc.path("paths").path(PATH).path("get");
        assertThat(op.at("/security/0/bearerAuth").isArray()).isTrue();
        assertThat(op.path("parameters").size()).isEqualTo(5);
        assertThat(op.path("parameters").toString()).contains("SHOOTING", "EDITING", "POPULAR", "NAME", "RECENT",
                "contestId", "page", "size").doesNotContain("memberId");
        for (var param : op.path("parameters")) {
            switch (param.path("name").asString()) {
                case "page", "size" -> assertThat(param.at("/schema/type").asString()).isEqualTo("integer");
                case "sort" -> assertThat(param.at("/schema/default").asString()).isEqualTo("POPULAR");
            }
        }
        assertThat(op.path("responses").toString()).contains("200", "INVALID_REQUEST", "UNAUTHORIZED",
                "CONTEST_NOT_FOUND", "INTERNAL_ERROR");
        var fields = doc.at("/components/schemas/ContestEntryPageResponse/properties");
        assertThat(fields.propertyNames()).containsExactlyInAnyOrder("content", "page", "size", "last",
                "totalPages", "totalElements", "totalVoteCount");
        var item = doc.at(fields.at("/content/items/$ref").asString().substring(1));
        assertThat(item.path("properties").propertyNames()).containsExactlyInAnyOrder(
                "entryId", "title", "imageUrl", "authorName", "voteCount", "voted", "isMine");
        assertThat(item.at("/properties/isMine/type").asString()).isEqualTo("boolean");
        assertThat(item.at("/properties/isMine/description").asString()).contains("로그인 회원 본인");
        assertThat(item.path("required").toString()).contains("\"isMine\"");
    }

    private ResultActions list(String query) throws Exception {
        return mvc.perform(get(PATH + query, contest.getId()).header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("OK"));
    }

    private String bearer() {
        return "Bearer " + jwt.createAccessToken(me.getId());
    }

    private Contest round() {
        var start = LocalDate.of(2026, 12, 1);
        var round = new Contest("Winter", "Snow", start, start.plusDays(10), null, ContestStatus.CLOSED);
        em.persist(round);
        return round;
    }

    private Member member() {
        var member = Member.createKakaoMember(++kakaoId);
        em.persist(member);
        return member;
    }

    private ContestEntry entry(Contest round, ContestCategory category, String title, int day) {
        var author = member();
        jdbc.update("UPDATE member SET nickname = ? WHERE member_id = ?", "Author " + title, author.getId());
        jdbc.update("INSERT INTO expert (member_id, created_at, updated_at) VALUES (?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                author.getId());
        var expert = em.getReference(Expert.class, author.getId());
        var entry = new ContestEntry(round, expert, category, title, "contest/" + title + ".jpg", null);
        em.persist(entry);
        em.flush();
        jdbc.update("UPDATE contest_entry SET created_at = ? WHERE entry_id = ?",
                LocalDate.of(2026, 12, day).atStartOfDay(), entry.getId());
        return entry;
    }

    private void vote(ContestEntry entry, Member voter) {
        em.persist(new ContestVote(entry, voter));
        em.flush();
    }
}
