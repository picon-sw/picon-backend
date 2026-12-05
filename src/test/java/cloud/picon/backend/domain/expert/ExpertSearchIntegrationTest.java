package cloud.picon.backend.domain.expert;

import cloud.picon.backend.domain.expert.dto.*;
import cloud.picon.backend.domain.expert.entity.Specialty;
import cloud.picon.backend.domain.expert.service.ExpertQueryService;
import cloud.picon.backend.domain.expert.service.ExpertService;
import cloud.picon.backend.domain.expert.repository.ExpertSearchRepository;
import cloud.picon.backend.global.apipayload.PageResponse;
import cloud.picon.backend.global.apipayload.code.ErrorCode;
import cloud.picon.backend.global.jwt.JwtProvider;
import cloud.picon.backend.global.s3.S3ImageUrlProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:expert-search-test;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=MEMBER",
        "springdoc.api-docs.enabled=true",
        "app.swagger.username=swagger-test",
        "app.swagger.password=swagger-test"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class ExpertSearchIntegrationTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired ExpertQueryService queryService;
    @Autowired ExpertService expertService;
    @Autowired MockMvc mvc;
    @Autowired JwtProvider jwtProvider;
    @Autowired JwtEncoder jwtEncoder;
    @Autowired PlatformTransactionManager transactionManager;
    @MockitoBean S3ImageUrlProvider imageUrlProvider;
    @MockitoSpyBean ExpertSearchRepository repository;

    private String authorization;

    @BeforeEach
    void setUp() {
        // MySQL checks self-referencing foreign keys row by row during fixture cleanup.
        jdbc.update("UPDATE photo_style SET upper_photo_style_id = NULL WHERE upper_photo_style_id IS NOT NULL");
        for (String table : new String[]{"favorite", "expert_image", "expert_region", "expert_photo_style", "expert_specialty", "expert", "photo_style", "region", "member"}) {
            jdbc.update("DELETE FROM " + table);
        }
        member(1, "서하", "자연스러운 순간");
        member(2, "지훈", "졸업 전문");
        member(3, "은슬", "편집");
        member(4, "!100%_shot", null);
        member(5, null, "hidden");
        member(6, "   ", "hidden");
        member(7, "not-expert", "hidden");
        member(98, "other viewer", null);
        member(99, "viewer", null);
        for (int id = 1; id <= 6; id++) {
            jdbc.update("INSERT INTO expert(member_id, career_years, avg_rating, review_count, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?)", id, id == 1 ? 3 : 5,
                    id <= 3 ? "4.9" : "3.5", id == 1 ? 20 : 30,
                    id == 1 ? "2026-01-01 00:00:00" : "2026-01-02 00:00:00", "2026-01-02 00:00:00");
        }
        jdbc.update("""
                INSERT INTO expert_specialty (expert_specialty_id, member_id, name, base_price, created_at, updated_at)
                VALUES (1, 1, 'SHOOTING', 80000, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                       (2, 1, 'EDITING', 30000, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                       (3, 2, 'SHOOTING', 50000, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                       (4, 2, 'EDITING', 90000, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                       (5, 3, 'SHOOTING', 100000, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                       (6, 3, 'EDITING', 20000, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                       (7, 4, 'SHOOTING', 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """);
        jdbc.update("INSERT INTO photo_style (photo_style_id, name) VALUES (10,'졸업사진'),(11,'차분한')");
        jdbc.update("""
                INSERT INTO expert_photo_style (expert_photo_style_id, member_id, photo_style_id, created_at)
                VALUES (1, 1, 10, CURRENT_TIMESTAMP), (2, 2, 10, CURRENT_TIMESTAMP), (3, 3, 11, CURRENT_TIMESTAMP)
                """);
        jdbc.update("""
                INSERT INTO region (region_code, first_depth, second_depth, third_depth)
                VALUES (1111000000, '서울특별시', '종로구', NULL),
                       (1165000000, '서울특별시', '서초구', NULL)
                """);
        jdbc.update("""
                INSERT INTO expert_region (expert_region_id, member_id, region_code, created_at)
                VALUES (1, 1, 1111000000, CURRENT_TIMESTAMP), (2, 1, 1165000000, CURRENT_TIMESTAMP),
                       (3, 2, 1111000000, CURRENT_TIMESTAMP), (4, 3, 1165000000, CURRENT_TIMESTAMP)
                """);
        jdbc.update("""
                INSERT INTO favorite (favorite_id, member_id, expert_member_id, created_at)
                VALUES (1, 99, 1, CURRENT_TIMESTAMP), (3, 98, 2, CURRENT_TIMESTAMP)
                """);
        image(101, 1, "SHOOTING", "2026-01-01 00:00:00");
        image(102, 1, "SHOOTING", "2026-01-01 00:00:00");
        image(103, 1, "EDITING", "2026-01-03 00:00:00");
        image(201, 2, "EDITING", "2026-01-01 00:00:00");
        authorization = "Bearer " + jwtProvider.createAccessToken(99L);
        when(imageUrlProvider.getImageUrl(anyString())).thenAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return "https://signed.example/" + invocation.getArgument(0);
        });
    }

    private void member(long id, String name, String introduction) {
        jdbc.update("INSERT INTO member(member_id,nickname,introduction,created_at,updated_at) VALUES (?,?,?,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)", id, name, introduction);
    }

    private void image(long id, long memberId, String specialty, String createdAt) {
        jdbc.update("INSERT INTO expert_image(expert_image_id,member_id,image_key,specialty,created_at,updated_at) VALUES (?,?,?,?,?,?)",
                id, memberId, "portfolio/" + id + ".jpg", specialty, createdAt, createdAt);
    }

    private ExpertSearchCondition condition(String keyword, Specialty specialty, Long style, Long region,
                                            Integer min, Integer max, Integer career, ExpertSort sort, int page, int size) {
        return new ExpertSearchCondition(keyword, specialty, style, region, List.of(), min, max, career, null, sort, page, size);
    }

    private ExpertSearchData search(String keyword) {
        return queryService.search(condition(keyword, null, null, null, null, null, null, ExpertSort.RATING, 0, 10), 99);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   ", "\t", "\n", "\r", "\r\n", "\f", "\u000B", " \t\r\n\f ",
            "\u0085", "\u00A0", "\u1680", "\u2000", "\u2007", "\u200A", "\u2028", "\u2029", "\u202F", "\u205F", "\u3000", " \t\u00A0\u3000\n"})
    void blankNicknamesAreExcludedBeforePaginationAndCount(String nickname) throws Exception {
        // 원래 첫 번째 전문가를 숨겨 DB의 LIMIT 적용 전에 제외되는지 확인한다.
        jdbc.update("UPDATE member SET nickname = ? WHERE member_id = 3", nickname);
        mvc.perform(get("/api/experts?size=2").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(2, 1)))
                .andExpect(jsonPath("$.result.totalElements").value(3))
                .andExpect(jsonPath("$.result.totalPages").value(2))
                .andExpect(jsonPath("$.result.last").value(false));
        mvc.perform(get("/api/experts?size=2&page=1").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(4)))
                .andExpect(jsonPath("$.result.totalElements").value(3))
                .andExpect(jsonPath("$.result.last").value(true));
        // 소개 검색으로 매칭되더라도 닉네임 노출 조건은 동일하게 적용한다.
        mvc.perform(get("/api/experts").param("keyword", "편집").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content").isEmpty())
                .andExpect(jsonPath("$.result.totalElements").value(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\t은슬\n", " \r은 슬\t", "\u3000은슬\u00A0", "\\t"})
    void nicknamesWithNonWhitespaceCharactersRemainVisibleAndUnchanged(String nickname) throws Exception {
        jdbc.update("UPDATE member SET nickname = ? WHERE member_id = 3", nickname);
        mvc.perform(get("/api/experts?size=2").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(3, 2)))
                .andExpect(jsonPath("$.result.content[0].nickname").value(nickname))
                .andExpect(jsonPath("$.result.totalElements").value(4));
    }

    @Test
    void defaultOrderIsExpertBasedAndRelationshipsDoNotMultiplyCards() {
        var result = search(null);
        assertThat(result.totalElements()).isEqualTo(4);
        assertThat(result.content()).extracting(ExpertData::expertId).containsExactly(3L, 2L, 1L, 4L);
        var expert = result.content().get(2);
        assertThat(expert.specialties()).hasSize(2);
        assertThat(expert.regions()).extracting(ExpertRegionResponse::regionCode).containsExactly(1111000000L, 1165000000L);
        assertThat(expert.regions().getFirst().name()).isEqualTo("서울특별시 종로구");
        assertThat(expert.isFavorite()).isTrue();
        assertThat(result.content().get(1).isFavorite()).isFalse();
    }

    @Test
    void keywordSearchesNicknameIntroductionAndExpertStyle() {
        assertThat(search(" 서하 ").content()).extracting(ExpertData::expertId).containsExactly(1L);
        assertThat(search("자연스러운").content()).extracting(ExpertData::expertId).containsExactly(1L);
        assertThat(search("졸업사진").content()).extracting(ExpertData::expertId).containsExactly(2L, 1L);
        assertThat(search("졸업 전문").content()).extracting(ExpertData::expertId).containsExactly(2L);
        assertThat(search("   ").totalElements()).isEqualTo(4);
    }

    @Test
    void percentUnderscoreAndEscapeCharacterAreLiteral() {
        for (String keyword : new String[]{"%", "_", "!", "!100%_"}) {
            assertThat(search(keyword).content()).extracting(ExpertData::expertId).containsExactly(4L);
        }
        assertThat(search("' OR 1=1 --").content()).isEmpty();
    }

    @Test
    void keywordMatchesDirectStylesAndTheirRegisteredMiddleParentsWithoutDuplicates() {
        insertKeywordStyleHierarchy();

        var result = search(" 증명사진 ");
        assertThat(result.content()).extracting(ExpertData::expertId).containsExactly(3L, 2L, 1L);
        assertThat(result.totalElements()).isEqualTo(3);
        assertThat(result.content().get(1).photoStyles()).isEmpty();
        assertThat(result.content().get(2).photoStyles())
                .containsExactly(new ExpertPhotoStyleResponse(201L, "프로필·증명"));
        assertThat(search("졸업사진").content()).extracting(ExpertData::expertId).containsExactly(4L);
        assertThat(search("잘못된 깊이").content()).isEmpty();
        assertThat(search("프로필 !%_").content()).extracting(ExpertData::expertId).containsExactly(3L, 1L);
        assertThat(search("프로필 !%x").content()).isEmpty();
    }

    @Test
    void hierarchyKeywordCombinesWithExistingFiltersAndKeepsStyleIdExact() throws Exception {
        insertKeywordStyleHierarchy();

        mvc.perform(get("/api/experts").header("Authorization", authorization)
                        .param("keyword", "증명사진").param("specialty", "SHOOTING")
                        .param("regionCode", "1111000000").param("minPrice", "70000").param("maxPrice", "90000")
                        .param("minCareerYears", "3").param("maxCareerYears", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(1)))
                .andExpect(jsonPath("$.result.totalElements").value(1));

        var exact = queryService.search(condition("증명사진", null, 204L, null,
                null, null, null, ExpertSort.RATING, 0, 10), 99);
        assertThat(exact.content()).extracting(ExpertData::expertId).containsExactly(2L);
        assertThat(exact.totalElements()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"rating", "latest"})
    void hierarchyKeywordKeepsStableOrderAndCountAcrossPages(String sort) throws Exception {
        insertKeywordStyleHierarchy();
        jdbc.update("UPDATE expert SET review_count = 30, created_at = '2026-01-02 00:00:00' WHERE member_id = 1");

        for (int page = 0; page < 3; page++) {
            var response = mvc.perform(get("/api/experts").header("Authorization", authorization)
                            .param("keyword", "증명사진").param("sort", sort)
                            .param("page", String.valueOf(page)).param("size", "2"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.result.totalElements").value(3))
                    .andExpect(jsonPath("$.result.totalPages").value(2))
                    .andExpect(jsonPath("$.result.last").value(page > 0));
            switch (page) {
                case 0 -> response.andExpect(jsonPath("$.result.content[*].expertId", contains(3, 2)));
                case 1 -> response.andExpect(jsonPath("$.result.content[*].expertId", contains(1)));
                default -> response.andExpect(jsonPath("$.result.content").isEmpty());
            }
        }
    }

    private void insertKeywordStyleHierarchy() {
        jdbc.update("UPDATE photo_style SET name = '기존 졸업 스타일' WHERE photo_style_id = 10");
        jdbc.update("INSERT INTO photo_style (photo_style_id, name) VALUES (200, '인물')");
        jdbc.update("""
                INSERT INTO photo_style (photo_style_id, name, upper_photo_style_id)
                VALUES (201, '프로필·증명', 200), (202, '단체', 200), (203, '기념', 200)
                """);
        jdbc.update("""
                INSERT INTO photo_style (photo_style_id, name, upper_photo_style_id)
                VALUES (204, '증명사진', 201), (205, '여권용 증명사진', 201), (206, '졸업사진', 203),
                       (207, '프로필 !%_', 201)
                """);
        jdbc.update("INSERT INTO photo_style (photo_style_id, name, upper_photo_style_id) VALUES (208, '잘못된 깊이', 204)");
        jdbc.update("""
                INSERT INTO expert_photo_style (member_id, photo_style_id, created_at)
                VALUES (1, 201, CURRENT_TIMESTAMP), (2, 204, CURRENT_TIMESTAMP),
                       (3, 201, CURRENT_TIMESTAMP), (3, 205, CURRENT_TIMESTAMP),
                       (4, 202, CURRENT_TIMESTAMP), (4, 203, CURRENT_TIMESTAMP)
                """);
        jdbc.update("UPDATE member SET nickname = ?, introduction = ? WHERE member_id = 3", "증명사진 작가", "증명사진 전문");
    }

    @Test
    void priceAndSpecialtyMustMatchTheSameRow() {
        var shooting = queryService.search(condition(null, Specialty.SHOOTING, null, null, null, 40000, null, ExpertSort.RATING, 0, 10), 99);
        assertThat(shooting.content()).extracting(ExpertData::expertId).containsExactly(4L);
        var range = queryService.search(condition(null, null, null, null, 40000, 70000, null, ExpertSort.RATING, 0, 10), 99);
        assertThat(range.content()).extracting(ExpertData::expertId).containsExactly(2L);
        assertThat(range.content().getFirst().specialties()).hasSize(2);
        var editing = queryService.search(condition(null, Specialty.EDITING, null, null, 30000, 30000, null, ExpertSort.RATING, 0, 10), 99);
        assertThat(editing.content()).extracting(ExpertData::expertId).containsExactly(1L);
        var free = queryService.search(condition(null, null, null, null, 0, 0, null, ExpertSort.RATING, 0, 10), 99);
        assertThat(free.content()).extracting(ExpertData::expertId).containsExactly(4L);
    }

    @Test
    void allFiltersAreAndedAndUnknownIdsReturnEmpty() {
        var result = queryService.search(condition("졸업", Specialty.SHOOTING, 10L, 1111000000L, 40000, 90000, 4, ExpertSort.RATING, 0, 10), 99);
        assertThat(result.content()).extracting(ExpertData::expertId).containsExactly(2L);
        assertThat(result.totalElements()).isEqualTo(1);
        assertThat(queryService.search(condition(null, null, 999L, null, null, null, null, ExpertSort.RATING, 0, 10), 99).content()).isEmpty();
        assertThat(queryService.search(condition(null, null, null, 999L, null, null, null, ExpertSort.RATING, 0, 10), 99).content()).isEmpty();
    }

    @Test
    void representativeImageUsesSpecialtyThenLatestAndFallsBack() {
        var all = search(null);
        assertThat(all.content().get(2).representativeImageKey()).isEqualTo("portfolio/103.jpg");
        assertThat(all.content().getFirst().representativeImageKey()).isNull();
        var shooting = queryService.search(condition(null, Specialty.SHOOTING, null, null, null, null, null, ExpertSort.RATING, 0, 10), 99);
        assertThat(shooting.content().get(2).representativeImageKey()).isEqualTo("portfolio/102.jpg");
        assertThat(shooting.content().get(1).representativeImageKey()).isEqualTo("portfolio/201.jpg");
        assertThat(shooting.content().getFirst().representativeImageKey()).isNull();
    }

    @Test
    void paginationCountsExpertsAndKeepsStableOrder() {
        var first = queryService.search(condition(null, null, null, null, null, null, null, ExpertSort.RATING, 0, 2), 99);
        var second = queryService.search(condition(null, null, null, null, null, null, null, ExpertSort.RATING, 1, 2), 99);
        assertThat(first.content()).extracting(ExpertData::expertId).containsExactly(3L, 2L);
        assertThat(second.content()).extracting(ExpertData::expertId).containsExactly(1L, 4L);
        assertThat(second.totalElements()).isEqualTo(4);
        var latest = queryService.search(condition(null, null, null, null, null, null, null, ExpertSort.LATEST, 0, 10), 99);
        assertThat(latest.content()).extracting(ExpertData::expertId).containsExactly(4L, 3L, 2L, 1L);
        var distant = queryService.search(condition(null, null, null, null, null, null, null, ExpertSort.RATING, Integer.MAX_VALUE, 100), 99);
        assertThat(distant.content()).isEmpty();
        assertThat(distant.totalElements()).isEqualTo(4);
        assertThat(PageResponse.of(distant.content(), distant.page(), distant.size(), distant.totalElements()).last()).isTrue();
    }

    @Test
    void httpResponseUsesCommonWrapperFullRelationsAndViewerFavorite() throws Exception {
        mvc.perform(get("/api/experts").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.result.content[*].expertId", contains(3, 2, 1, 4)))
                .andExpect(jsonPath("$.result.content[2].isFavorite").value(true))
                .andExpect(jsonPath("$.result.content[1].isFavorite").value(false))
                .andExpect(jsonPath("$.result.content[2].specialties.length()").value(2))
                .andExpect(jsonPath("$.result.content[2].regions.length()").value(2))
                .andExpect(jsonPath("$.result.page").value(0))
                .andExpect(jsonPath("$.result.size").value(10))
                .andExpect(jsonPath("$.result.totalElements").value(4))
                .andExpect(jsonPath("$.result.totalPages").value(1))
                .andExpect(jsonPath("$.result.last").value(true))
                .andExpect(jsonPath("$.result.length()").value(6));
        verify(repository).count(any());
        verify(repository).findPage(any(), eq(99L));
        verify(repository).findSpecialties(anyList());
        verify(repository).findRegions(anyList());
        verify(repository).findMiddlePhotoStyles(List.of(3L, 2L, 1L, 4L));
        verify(repository).findRepresentativeImages(anyList(), isNull());
        verifyNoMoreInteractions(repository);
    }

    @Test
    void listPhotoStylesIncludeOnlyDirectMiddleStylesAndKeepPageOrder() throws Exception {
        insertPhotoStyleHierarchy();

        mvc.perform(get("/api/experts?size=3").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(3, 2, 1)))
                .andExpect(jsonPath("$.result.content[0].photoStyles").isArray())
                .andExpect(jsonPath("$.result.content[0].photoStyles").isEmpty())
                .andExpect(jsonPath("$.result.content[1].photoStyles[*].photoStyleId", contains(101)))
                .andExpect(jsonPath("$.result.content[2].photoStyles[*].photoStyleId", contains(101, 102)))
                .andExpect(jsonPath("$.result.content[2].photoStyles[*].name", contains("Portrait", "Celebration")))
                .andExpect(jsonPath("$.result.content[2].photoStyles[0].length()").value(2))
                .andExpect(jsonPath("$.result.totalElements").value(4))
                .andExpect(jsonPath("$.result.totalPages").value(2))
                .andExpect(jsonPath("$.result.last").value(false));

        mvc.perform(get("/api/experts?size=3&page=1").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(4)))
                .andExpect(jsonPath("$.result.content[0].photoStyles").isArray())
                .andExpect(jsonPath("$.result.content[0].photoStyles").isEmpty())
                .andExpect(jsonPath("$.result.totalElements").value(4))
                .andExpect(jsonPath("$.result.last").value(true));

        verify(repository).findMiddlePhotoStyles(List.of(3L, 2L, 1L));
        verify(repository).findMiddlePhotoStyles(List.of(4L));
        verify(repository, times(2)).findMiddlePhotoStyles(anyList());
    }

    @Test
    void listAndDetailReturnTheSameMiddleStylesWithDirectSearchFilters() throws Exception {
        insertPhotoStyleHierarchy();

        mvc.perform(get("/api/experts").header("Authorization", authorization)
                        .param("photoStyleId", "103").param("specialty", "SHOOTING")
                        .param("keyword", "Passport").param("regionCode", "1111000000")
                        .param("minCareerYears", "3").param("maxCareerYears", "3").param("sort", "latest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(1)))
                .andExpect(jsonPath("$.result.content[0].photoStyles[*].photoStyleId", contains(101, 102)))
                .andExpect(jsonPath("$.result.content[0].photoStyles[0].name").value("Portrait"))
                .andExpect(jsonPath("$.result.content[0].photoStyles[0].length()").value(2))
                .andExpect(jsonPath("$.result.totalElements").value(1));

        mvc.perform(get("/api/experts/1").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.photoStyles[*].photoStyleId", contains(101, 102)))
                .andExpect(jsonPath("$.result.photoStyles[*].name", contains("Portrait", "Celebration")))
                .andExpect(jsonPath("$.result.photoStyles[0].length()").value(2));
    }

    private void insertPhotoStyleHierarchy() {
        jdbc.update("INSERT INTO photo_style (photo_style_id, name) VALUES (100, 'People')");
        jdbc.update("""
                INSERT INTO photo_style (photo_style_id, name, upper_photo_style_id)
                VALUES (101, 'Portrait', 100), (102, 'Celebration', 100), (105, 'Unlinked parent', 100)
                """);
        jdbc.update("INSERT INTO photo_style (photo_style_id, name, upper_photo_style_id) VALUES (103, 'Passport', 105)");
        jdbc.update("INSERT INTO photo_style (photo_style_id, name, upper_photo_style_id) VALUES (104, 'Too deep', 103)");
        jdbc.update("""
                INSERT INTO expert_photo_style (expert_photo_style_id, member_id, photo_style_id, created_at)
                VALUES (101, 1, 102, CURRENT_TIMESTAMP), (102, 1, 101, CURRENT_TIMESTAMP),
                       (103, 1, 100, CURRENT_TIMESTAMP), (104, 1, 103, CURRENT_TIMESTAMP),
                       (105, 1, 104, CURRENT_TIMESTAMP), (106, 2, 101, CURRENT_TIMESTAMP),
                       (107, 3, 100, CURRENT_TIMESTAMP)
                """);
    }

    @Test
    void httpFiltersAndAllSpecialtiesAreReturned() throws Exception {
        mvc.perform(get("/api/experts").header("Authorization", authorization)
                        .param("keyword", " 졸업 ").param("specialty", "SHOOTING")
                        .param("minPrice", "40000").param("maxPrice", "90000")
                        .param("minCareerYears", "4").param("photoStyleId", "10").param("regionCode", "1111000000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(2)))
                .andExpect(jsonPath("$.result.content[0].specialties.length()").value(2))
                .andExpect(jsonPath("$.result.content[0].representativeImage").value("https://signed.example/portfolio/201.jpg"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "?maxCareerYears="})
    void absentOrEmptyCareerMaximumKeepsDefaultSearch(String query) throws Exception {
        mvc.perform(get("/api/experts" + query).header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(3, 2, 1, 4)))
                .andExpect(jsonPath("$.result.totalElements").value(4));
    }

    @Test
    void careerBoundsAreInclusiveAndIndependent() throws Exception {
        jdbc.update("UPDATE expert SET career_years = 0 WHERE member_id = 2");
        jdbc.update("UPDATE expert SET career_years = 2 WHERE member_id = 1");

        assertCareerSearch("?maxCareerYears=0", 2);
        assertCareerSearch("?maxCareerYears=2", 2, 1);
        assertCareerSearch("?minCareerYears=2", 3, 1, 4);
        assertCareerSearch("?minCareerYears=1&maxCareerYears=2", 1);
        assertCareerSearch("?minCareerYears=2&maxCareerYears=2", 1);
    }

    private void assertCareerSearch(String query, Integer... expertIds) throws Exception {
        mvc.perform(get("/api/experts" + query).header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(expertIds)))
                .andExpect(jsonPath("$.result.totalElements").value(expertIds.length));
    }

    @Test
    void careerMaximumCombinesWithExistingFilters() throws Exception {
        jdbc.update("UPDATE expert SET career_years = 2 WHERE member_id IN (1, 3, 4)");

        assertCareerSearch("?maxCareerYears=2", 3, 1, 4);
        assertCareerSearch("?maxCareerYears=2&specialty=EDITING", 3, 1);
        assertCareerSearch("?maxCareerYears=2&regionCode=1111000000", 1);
        assertCareerSearch("?maxCareerYears=2&minPrice=40000&maxPrice=90000", 1);
        assertCareerSearch("?maxCareerYears=2&photoStyleId=10", 1);
        mvc.perform(get("/api/experts?maxCareerYears=2").param("keyword", "졸업")
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(1)))
                .andExpect(jsonPath("$.result.totalElements").value(1));
        mvc.perform(get("/api/experts").header("Authorization", authorization)
                        .param("minCareerYears", "1").param("maxCareerYears", "2")
                        .param("keyword", "졸업").param("specialty", "SHOOTING")
                        .param("minPrice", "40000").param("maxPrice", "90000")
                        .param("photoStyleId", "10").param("regionCode", "1111000000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(1)))
                .andExpect(jsonPath("$.result.totalElements").value(1));
    }

    @Test
    void careerMaximumPreservesSortAndPagination() throws Exception {
        jdbc.update("UPDATE expert SET career_years = 2 WHERE member_id IN (1, 2, 4)");

        assertCareerSearch("?maxCareerYears=2&sort=rating", 2, 1, 4);
        mvc.perform(get("/api/experts?maxCareerYears=2&sort=latest&size=2")
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(4, 2)))
                .andExpect(jsonPath("$.result.totalElements").value(3))
                .andExpect(jsonPath("$.result.totalPages").value(2))
                .andExpect(jsonPath("$.result.last").value(false));
        mvc.perform(get("/api/experts?maxCareerYears=2&sort=latest&size=2&page=1")
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(1)))
                .andExpect(jsonPath("$.result.totalElements").value(3))
                .andExpect(jsonPath("$.result.totalPages").value(2))
                .andExpect(jsonPath("$.result.last").value(true));
    }

    @Test
    void httpRepresentativeImageUsesFieldPriorityAndTieBreak() throws Exception {
        mvc.perform(get("/api/experts").header("Authorization", authorization)
                        .param("keyword", "서하").param("specialty", "SHOOTING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[0].representativeImage").value("https://signed.example/portfolio/102.jpg"));
        verify(imageUrlProvider).getImageUrl("portfolio/102.jpg");
    }

    @Test
    void httpLatestAndPaginationUseStableExpertOrder() throws Exception {
        mvc.perform(get("/api/experts").header("Authorization", authorization)
                        .param("sort", "latest").param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(2, 1)))
                .andExpect(jsonPath("$.result.totalElements").value(4))
                .andExpect(jsonPath("$.result.totalPages").value(2))
                .andExpect(jsonPath("$.result.last").value(true));
    }

    @ParameterizedTest
    @ValueSource(strings = {"keyword=missing", "regionCode=999", "photoStyleId=999", "page=100", "page=2147483647&size=100"})
    void httpEmptyResultsAndOutOfRangePagesDoNotSignImages(String query) throws Exception {
        mvc.perform(get("/api/experts?" + query).header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content").isEmpty())
                .andExpect(jsonPath("$.result.last").value(true));
        verifyNoInteractions(imageUrlProvider);
        verify(repository).count(any());
        verifyNoMoreInteractions(repository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"sort=unknown", "sort=RATING", "sort=", "sort=rating%3BDROP",
            "specialty=SHOOTING_EDITING", "specialty=unknown", "page=-1", "page=abc", "page=2147483648",
            "size=0", "size=-1", "size=101", "size=abc", "minPrice=-1", "maxPrice=-1",
            "minPrice=10&maxPrice=9", "minPrice=abc", "maxPrice=2147483648",
            "minCareerYears=-1", "minCareerYears=abc", "photoStyleId=abc", "regionCode=abc",
            "minCareerYears=3&maxCareerYears=2", "maxCareerYears=-1", "maxCareerYears=abc",
            "maxCareerYears=1.5", "maxCareerYears=2147483648"})
    void httpInvalidParametersReturn400WithoutQueries(String query) throws Exception {
        mvc.perform(get("/api/experts?" + query).header("Authorization", authorization))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(repository, imageUrlProvider);
    }

    @Test
    void zeroPriceAndMaximumPageSizeAreValid() throws Exception {
        mvc.perform(get("/api/experts?minPrice=0&maxPrice=0&size=100").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(4)))
                .andExpect(jsonPath("$.result.content[0].profileImage").value(nullValue()))
                .andExpect(jsonPath("$.result.content[0].representativeImage").value(nullValue()));
        verifyNoInteractions(imageUrlProvider);
    }

    @Test
    void profileKeyIsSignedOnceAndOriginalKeyIsPreserved() throws Exception {
        jdbc.update("UPDATE member SET profile_image = ? WHERE member_id = 1", "portfolio/103.jpg");
        mvc.perform(get("/api/experts?keyword=서하").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[0].profileImage").value("https://signed.example/portfolio/103.jpg"))
                .andExpect(jsonPath("$.result.content[0].representativeImage").value("https://signed.example/portfolio/103.jpg"));
        verify(imageUrlProvider, times(1)).getImageUrl("portfolio/103.jpg");
        verifyNoMoreInteractions(imageUrlProvider);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    void absentProfileReturnsExplicitNullWithoutSigning(String profile) throws Exception {
        jdbc.update("UPDATE member SET profile_image = ? WHERE member_id = 4", profile);
        mvc.perform(get("/api/experts?keyword=!100").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[0].profileImage").value(nullValue()))
                .andExpect(jsonPath("$.result.content[0].representativeImage").value(nullValue()));
        verifyNoInteractions(imageUrlProvider);
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://example.com/p.jpg", "http://example.com/p.jpg", " HTTPS://example.com/p.jpg ",
            "//example.com/p.jpg", "s3://bucket/p.jpg"})
    void completeProfileUrlsAreRejectedBeforeAnySigning(String profile) throws Exception {
        jdbc.update("UPDATE member SET profile_image = ? WHERE member_id = 1", profile);
        mvc.perform(get("/api/experts?keyword=서하").header("Authorization", authorization))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        verifyNoInteractions(imageUrlProvider);
    }

    @ParameterizedTest
    @ValueSource(ints = {80000, 90000})
    void databaseRejectsDuplicateSpecialtyRegardlessOfPrice(int price) {
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO expert_specialty (expert_specialty_id, member_id, name, base_price, created_at, updated_at)
                VALUES (99, 1, 'SHOOTING', ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, price)).isInstanceOf(DuplicateKeyException.class);
    }

    @ParameterizedTest
    @CsvSource({
            "강남, 1", "강남구, 1",
            "마포, 2", "마포구, 2",
            "서울, 3", "서울특별시, 3",
            "경기, 4", "경기도, 4"
    })
    void keywordMatchesRegisteredCityProvinceAndDistrictNames(String keyword, int expertId) throws Exception {
        jdbc.update("UPDATE region SET first_depth = '테스트도', second_depth = '테스트시'");
        jdbc.update("""
                INSERT INTO region (region_code, first_depth, second_depth, third_depth)
                VALUES (1168000000, '테스트도', '강남구', NULL),
                       (1144000000, '테스트도', '마포구', NULL),
                       (1156000000, '서울특별시', '영등포구', NULL),
                       (4100000000, '경기도', NULL, NULL)
                """);
        jdbc.update("""
                INSERT INTO expert_region (member_id, region_code, created_at)
                VALUES (1, 1168000000, CURRENT_TIMESTAMP), (2, 1144000000, CURRENT_TIMESTAMP),
                       (3, 1156000000, CURRENT_TIMESTAMP), (4, 4100000000, CURRENT_TIMESTAMP)
                """);

        mvc.perform(get("/api/experts").header("Authorization", authorization).queryParam("keyword", keyword))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(expertId)))
                .andExpect(jsonPath("$.result.totalElements").value(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"서초동", "부산", "서울특별시 서초구"})
    void keywordIgnoresThirdDepthUnregisteredRegionsAndCombinedNames(String keyword) throws Exception {
        jdbc.update("UPDATE region SET third_depth = '서초동' WHERE region_code = 1165000000");
        jdbc.update("INSERT INTO region (region_code, first_depth, second_depth) VALUES (2611000000, '부산광역시', '중구')");

        mvc.perform(get("/api/experts").header("Authorization", authorization).queryParam("keyword", keyword))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content").isEmpty())
                .andExpect(jsonPath("$.result.totalElements").value(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"%", "_", "!"})
    void regionKeywordTreatsLikeSpecialCharactersAsLiteral(String keyword) throws Exception {
        jdbc.update("UPDATE region SET second_depth = '테스트!100%_구' WHERE region_code = 1111000000");
        jdbc.update("UPDATE member SET nickname = '다른 전문가' WHERE member_id = 4");

        mvc.perform(get("/api/experts").header("Authorization", authorization).queryParam("keyword", keyword))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(2, 1)))
                .andExpect(jsonPath("$.result.totalElements").value(2));
    }

    @ParameterizedTest
    @ValueSource(strings = {"regionCode=1111000000", "regionCodes=999&regionCodes=1111000000"})
    void regionKeywordAndExactCodeFiltersCanMatchDifferentRegisteredRegions(String query) throws Exception {
        mvc.perform(get("/api/experts?" + query).header("Authorization", authorization)
                        .queryParam("keyword", "서초"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(1)))
                .andExpect(jsonPath("$.result.totalElements").value(1))
                .andExpect(jsonPath("$.result.content[0].regions[*].regionCode", contains(1111000000, 1165000000)));
    }

    @Test
    void regionKeywordCombinesWithSpecialtyPriceCareerAndDirectPhotoStyleFilters() throws Exception {
        mvc.perform(get("/api/experts").header("Authorization", authorization)
                        .queryParam("keyword", "서울").queryParam("specialty", "SHOOTING")
                        .queryParam("minPrice", "70000").queryParam("maxPrice", "90000")
                        .queryParam("minCareerYears", "3").queryParam("maxCareerYears", "3")
                        .queryParam("photoStyleId", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(1)))
                .andExpect(jsonPath("$.result.totalElements").value(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"rating", "latest"})
    void regionKeywordCountsEachExpertOnceAcrossSortedPages(String sort) throws Exception {
        // Expert 1 matches by nickname and by two regions. The other experts each match by region.
        jdbc.update("UPDATE member SET nickname = '서울 전문가' WHERE member_id = 1");
        jdbc.update("UPDATE expert SET created_at = '2026-01-03 00:00:00' WHERE member_id = 1");
        var expectedOrder = sort.equals("rating") ? List.of(3, 2, 1) : List.of(1, 3, 2);
        for (int page = 0; page <= expectedOrder.size(); page++) {
            var response = mvc.perform(get("/api/experts").header("Authorization", authorization)
                            .queryParam("keyword", "서울").queryParam("sort", sort)
                            .queryParam("size", "1").queryParam("page", String.valueOf(page)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.result.totalElements").value(3))
                    .andExpect(jsonPath("$.result.totalPages").value(3))
                    .andExpect(jsonPath("$.result.last").value(page >= 2));
            if (page == expectedOrder.size()) {
                response.andExpect(jsonPath("$.result.content").isEmpty());
            } else {
                response.andExpect(jsonPath("$.result.content[*].expertId", contains(expectedOrder.get(page))));
            }
        }
    }

    @Test
    void singleRegionCodesValueMatchesExactlyAndKeepsAllCardRegions() throws Exception {
        mvc.perform(get("/api/experts").header("Authorization", authorization)
                        .queryParam("regionCodes", "1111000000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(2, 1)))
                .andExpect(jsonPath("$.result.totalElements").value(2))
                .andExpect(jsonPath("$.result.content[1].regions[*].regionCode", contains(1111000000, 1165000000)))
                .andExpect(jsonPath("$.result.content[1].specialties").isArray())
                .andExpect(jsonPath("$.result.content[1].photoStyles").isArray())
                .andExpect(jsonPath("$.result.content[1].isFavorite").value(true));
    }

    @ParameterizedTest
    @ValueSource(strings = {"rating", "latest"})
    void repeatedRegionCodesUseOrWithoutDuplicatingExpertsAcrossPages(String sort) throws Exception {
        jdbc.update("UPDATE expert SET review_count = 30, created_at = '2026-01-02 00:00:00' WHERE member_id = 1");
        for (int page = 0; page <= 3; page++) {
            var response = mvc.perform(get("/api/experts").header("Authorization", authorization)
                            .queryParam("regionCodes", "1111000000", "1165000000", "1111000000")
                            .queryParam("sort", sort).queryParam("size", "1").queryParam("page", String.valueOf(page)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.result.totalElements").value(3))
                    .andExpect(jsonPath("$.result.totalPages").value(3))
                    .andExpect(jsonPath("$.result.last").value(page >= 2));
            if (page == 3) {
                response.andExpect(jsonPath("$.result.content").isEmpty());
            } else {
                response.andExpect(jsonPath("$.result.content[*].expertId", contains(3 - page)));
            }
        }
    }

    @Test
    void acceptsTwentyRegionCodes() throws Exception {
        String[] codes = IntStream.rangeClosed(1, 20).mapToObj(Integer::toString).toArray(String[]::new);
        codes[0] = "1111000000";
        codes[1] = "1165000000";
        mvc.perform(get("/api/experts").header("Authorization", authorization)
                        .queryParam("keyword", "서울").queryParam("regionCodes", codes))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(3, 2, 1)))
                .andExpect(jsonPath("$.result.totalElements").value(3));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rejectsTwentyOneRegionCodesBeforeDeduplication(boolean includeDuplicate) throws Exception {
        String[] codes = IntStream.rangeClosed(1, 21).mapToObj(Integer::toString).toArray(String[]::new);
        if (includeDuplicate) {
            codes[20] = codes[0];
        }
        mvc.perform(get("/api/experts").header("Authorization", authorization)
                        .queryParam("keyword", "서울").queryParam("regionCodes", codes))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(repository, imageUrlProvider);
    }

    @Test
    void combinesRegionCodesAcrossProvincesAndIgnoresUnknownNumericCodes() throws Exception {
        jdbc.update("INSERT INTO region (region_code, first_depth, second_depth) VALUES (201, '테스트도', '테스트시')");
        jdbc.update("INSERT INTO expert_region (member_id, region_code, created_at) VALUES (4, 201, CURRENT_TIMESTAMP)");
        mvc.perform(get("/api/experts").header("Authorization", authorization)
                        .queryParam("regionCodes", "1111000000", "201", "999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(2, 1, 4)))
                .andExpect(jsonPath("$.result.totalElements").value(3));
        mvc.perform(get("/api/experts").header("Authorization", authorization).queryParam("regionCodes", "999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content").isEmpty())
                .andExpect(jsonPath("$.result.totalElements").value(0));
    }

    @Test
    void combinesRegionCodesWithHierarchyKeywordAndExistingFilters() throws Exception {
        insertKeywordStyleHierarchy();
        mvc.perform(get("/api/experts").header("Authorization", authorization)
                        .queryParam("regionCodes", "1111000000", "1165000000")
                        .queryParam("keyword", "증명사진").queryParam("photoStyleId", "201")
                        .queryParam("specialty", "SHOOTING")
                        .queryParam("minPrice", "70000").queryParam("maxPrice", "90000")
                        .queryParam("minCareerYears", "3").queryParam("maxCareerYears", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].expertId", contains(1)))
                .andExpect(jsonPath("$.result.totalElements").value(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"regionCodes=abc", "regionCodes=", "regionCodes=1111000000&regionCodes=",
            "regionCodes=9223372036854775808", "regionCodes=1111000000,1165000000",
            "regionCodes[]=1111000000", "regionCodes[0]=1111000000",
            "regionCodes=1111000000&regionCodes[]=1165000000",
            "regionCode=1111000000&regionCodes=1165000000", "regionCode=&regionCodes=1165000000"})
    void rejectsMalformedOrConflictingRegionCodesBeforeSearch(String query) throws Exception {
        mvc.perform(get("/api/experts?" + query).header("Authorization", authorization))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(repository, imageUrlProvider);
    }

    @Test
    void openApiDocumentsSearchErrorExamplesAndHidesResolvedMemberId() throws Exception {
        String operation = "$.paths['/api/experts'].get";
        var response = mvc.perform(get("/api/v3/api-docs").with(httpBasic("swagger-test", "swagger-test")))
                .andExpect(status().isOk())
                .andExpect(jsonPath(operation + ".parameters[?(@.name == 'memberId')]").isEmpty())
                .andExpect(jsonPath(operation + ".parameters[?(@.name == 'parameters')]").isEmpty())
                .andExpect(jsonPath(operation + ".description", org.hamcrest.Matchers.containsString(
                        "소분류 스타일명이 일치하면 해당 소분류의 부모 중분류를 직접 등록한 전문가도 검색 후보에 포함합니다.")));
        String regionCodes = operation + ".parameters[?(@.name == 'regionCodes')]";
        response.andExpect(jsonPath(regionCodes + ".in", contains("query")))
                .andExpect(jsonPath(regionCodes + ".schema.type", contains("array")))
                .andExpect(jsonPath(regionCodes + ".schema.items.format", contains("int64")))
                .andExpect(jsonPath(operation + ".parameters[?(@.name == 'regionCode')].schema.format", contains("int64")));
        var document = new JsonMapper().readTree(response.andReturn().getResponse().getContentAsByteArray());
        var regionParameter = document.at("/paths/~1api~1experts/get/parameters").valueStream()
                .filter(parameter -> parameter.path("name").asText().equals("regionCodes"))
                .findFirst().orElseThrow();
        assertThat(document.at("/paths/~1api~1experts/get/description").asText())
                .contains("등록 활동 지역의 시·도 및 시·군·구 명칭");
        assertThat(regionParameter.path("required").asBoolean(false)).isFalse();
        assertThat(regionParameter.path("schema").path("maxItems").asInt()).isEqualTo(20);
        assertThat(regionParameter.path("description").asText()).contains("중복 제거 전 최대 20개");
        assertThat(regionParameter.path("style").asText("form")).isEqualTo("form");
        assertThat(regionParameter.path("explode").asBoolean(true)).isTrue();
        String maxCareerYears = operation + ".parameters[?(@.name == 'maxCareerYears')]";
        response.andExpect(jsonPath(maxCareerYears + ".in", contains("query")))
                .andExpect(jsonPath(maxCareerYears + ".required", contains(false)))
                .andExpect(jsonPath(maxCareerYears + ".schema.type", contains("integer")))
                .andExpect(jsonPath(maxCareerYears + ".schema.minimum", contains(0)));
        for (ErrorCode error : new ErrorCode[]{ErrorCode.INVALID_REQUEST, ErrorCode.UNAUTHORIZED, ErrorCode.INTERNAL_ERROR}) {
            String example = operation + ".responses['" + error.getStatus().value()
                    + "'].content['application/json'].examples['" + error.getCode() + "'].value";
            response.andExpect(jsonPath(example + ".isSuccess").value(false))
                    .andExpect(jsonPath(example + ".code").value(error.getCode()))
                    .andExpect(jsonPath(example + ".message").value(error.getMessage()))
                    .andExpect(jsonPath(example + ".result").doesNotExist());
        }
    }

    @Test
    void openApiDocumentsPhotoStylesOnExpertCards() throws Exception {
        var response = mvc.perform(get("/api/v3/api-docs").with(httpBasic("swagger-test", "swagger-test")))
                .andExpect(status().isOk()).andReturn().getResponse();
        JsonNode document = new JsonMapper().readTree(response.getContentAsByteArray());
        JsonNode responseSchema = document.path("paths").path("/api/experts").path("get")
                .path("responses").path("200").path("content").iterator().next().path("schema");
        JsonNode page = resolveSchema(document, resolveSchema(document, responseSchema).path("properties").path("result"));
        JsonNode card = resolveSchema(document, page.path("properties").path("content").path("items"));
        JsonNode photoStyles = card.path("properties").path("photoStyles");
        assertThat(photoStyles.path("type").asText()).isEqualTo("array");
        JsonNode style = resolveSchema(document, photoStyles.path("items")).path("properties");
        assertThat(style.path("photoStyleId").path("type").asText()).isEqualTo("integer");
        assertThat(style.path("photoStyleId").path("format").asText()).isEqualTo("int64");
        assertThat(style.path("name").path("type").asText()).isEqualTo("string");
    }

    private static JsonNode resolveSchema(JsonNode document, JsonNode schema) {
        String reference = schema.path("$ref").asText("");
        return reference.startsWith("#/") ? document.at(reference.substring(1)) : schema;
    }

    @Test
    void tokenMissingOrInvalidReturns401() throws Exception {
        mvc.perform(get("/api/experts?maxCareerYears=2")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/api/experts").header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        verifyNoInteractions(repository, imageUrlProvider);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"abc", "0", "-1", "+99", "99.0", "9223372036854775808"})
    void signedTokenWithInvalidMemberIdReturns401(String subject) throws Exception {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuedAt(now).expiresAt(now.plusSeconds(600));
        if (subject != null) {
            claims.subject(subject);
        }
        String token = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims.build())).getTokenValue();
        mvc.perform(get("/api/experts").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        verifyNoInteractions(repository, imageUrlProvider);
    }

    @Test
    void expiredOrForgedTokenReturns401() throws Exception {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().subject("99").issuedAt(now.minusSeconds(600)).expiresAt(now.minusSeconds(300)).build();
        String expired = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        mvc.perform(get("/api/experts").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        String token = authorization.substring("Bearer ".length());
        int start = token.lastIndexOf('.') + 1;
        String forged = token.substring(0, start) + (token.charAt(start) == 'A' ? 'B' : 'A') + token.substring(start + 1);
        mvc.perform(get("/api/experts").header("Authorization", "Bearer " + forged))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        verifyNoInteractions(repository, imageUrlProvider);
    }

    @Test
    void favoriteUsesAuthenticatedViewerInsteadOfExpertId() throws Exception {
        mvc.perform(get("/api/experts").header("Authorization", "Bearer " + jwtProvider.createAccessToken(98L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[1].isFavorite").value(true))
                .andExpect(jsonPath("$.result.content[2].isFavorite").value(false));
    }

    @Test
    void callerTransactionIsSuspendedWhileSigningAndResumedAfterSearch() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            var result = expertService.search(condition("서하", null, null, null, null, null, null, ExpertSort.RATING, 0, 10), 99);
            assertThat(result.content()).hasSize(1);
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
        });
        verify(imageUrlProvider).getImageUrl("portfolio/103.jpg");
    }

    @Test
    void signingFailureReturnsCommonInternalError() throws Exception {
        when(imageUrlProvider.getImageUrl(anyString())).thenThrow(new IllegalStateException("signing failed"));
        mvc.perform(get("/api/experts?keyword=서하").header("Authorization", authorization))
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
    }
}
