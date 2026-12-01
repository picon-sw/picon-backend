package cloud.picon.backend.domain.request;

import cloud.picon.backend.global.jwt.JwtProvider;
import cloud.picon.backend.global.s3.S3ImageUrlProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 다른 테스트 데이터와 섞이지 않도록 전용 H2 DB 사용
@SpringBootTest(properties =
        "spring.datasource.url=jdbc:h2:mem:expert-recommendation-test;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=MEMBER")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ExpertRecommendationIntegrationTest {

    private static final String PATH = "/api/requests/expert-recommendations";
    private static final long REQUESTER = 1;
    // 사진 스타일: 인물(1) > 프로필(11) > 프로필 소분류(1101), 인물(1) > 기념(12) > 졸업(1201),
    //            반려동물(2) > 기념(21) > 생일(2101)
    private static final long PORTRAIT = 1101;
    private static final long PET_BIRTHDAY = 2101;
    private static final long MAPO = 1144000000L;
    private static final long SEOUL = 1100000000L;
    private static final long MAPO_DONG = 1144010100L;
    private static final long SEODAEMUN = 1141000000L;
    private static final long HAEUNDAE = 2635000000L;
    private static final long SEJONG = 3600000000L;
    private static final LocalDateTime BASE_TIME = LocalDateTime.of(2026, 12, 1, 12, 0);

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtProvider jwtProvider;
    @MockitoBean S3ImageUrlProvider imageUrlProvider;

    private String authorization;

    @BeforeEach
    void setUp() {
        jdbc.update("UPDATE photo_style SET upper_photo_style_id = NULL");
        for (String table : new String[]{"expert_edit_item", "expert_image", "expert_region", "expert_photo_style",
                "expert_specialty", "expert", "member", "photo_style", "region"}) {
            jdbc.update("DELETE FROM " + table);
        }
        style(1, "인물", null);
        style(11, "프로필·증명", 1L);
        style(1101, "프로필", 11L);
        style(12, "기념", 1L);
        style(1201, "졸업", 12L);
        style(2, "반려동물", null);
        style(21, "기념", 2L);
        style(2101, "생일", 21L);
        region(SEOUL, "서울특별시", null, null);
        region(MAPO, "서울특별시", "마포구", null);
        region(MAPO_DONG, "서울특별시", "마포구", "아현동");
        region(SEODAEMUN, "서울특별시", "서대문구", null);
        region(HAEUNDAE, "부산광역시", "해운대구", null);
        region(SEJONG, "세종특별자치시", null, null);

        member(REQUESTER, "의뢰인", null);
        when(imageUrlProvider.getImageUrl(anyString())).thenAnswer(invocation -> {
            // 이미지 URL 서명은 DB 트랜잭션 밖에서 함
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return "https://signed.example/" + invocation.getArgument(0);
        });
        authorization = "Bearer " + jwtProvider.createAccessToken(REQUESTER);
    }

    private void style(long id, String name, Long upperId) {
        jdbc.update("INSERT INTO photo_style(photo_style_id, name, upper_photo_style_id) VALUES (?, ?, ?)",
                id, name, upperId);
    }

    private void region(long code, String first, String second, String third) {
        jdbc.update("INSERT INTO region(region_code, first_depth, second_depth, third_depth) VALUES (?, ?, ?, ?)",
                code, first, second, third);
    }

    // 온보딩을 마친 회원
    private void member(long id, String nickname, String profileImage) {
        jdbc.update("INSERT INTO member(member_id, nickname, profile_image, terms_agreed_at, privacy_agreed_at, "
                + "onboarded_at, created_at, updated_at) VALUES (?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, "
                + "CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", id, nickname, profileImage);
    }

    // 회원과 작가 생성. 분야별 가격은 촬영 80000, 보정 30000
    private void expert(long id, String nickname, double rating, int reviews, String... specialties) {
        member(id, nickname, null);
        expertOf(id, rating, reviews, specialties);
    }

    // 이미 있는 회원을 작가로 만듦
    private void expertOf(long id, double rating, int reviews, String... specialties) {
        jdbc.update("INSERT INTO expert(member_id, avg_rating, review_count, created_at, updated_at) "
                + "VALUES (?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", id, rating, reviews);
        for (String specialty : specialties) {
            jdbc.update("INSERT INTO expert_specialty(member_id, name, base_price, created_at, updated_at) "
                            + "VALUES (?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                    id, specialty, specialty.equals("SHOOTING") ? 80000 : 30000);
        }
    }

    private void shootingExpert(long id, double rating, int reviews, long middleStyle, long regionCode) {
        expert(id, "작가" + id, rating, reviews, "SHOOTING");
        linkStyle(id, middleStyle);
        linkRegion(id, regionCode);
    }

    private void linkStyle(long id, long styleId) {
        jdbc.update("INSERT INTO expert_photo_style(member_id, photo_style_id, created_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                id, styleId);
    }

    private void linkRegion(long id, long regionCode) {
        jdbc.update("INSERT INTO expert_region(member_id, region_code, created_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                id, regionCode);
    }

    private void editItems(long id, String... items) {
        for (String item : items) {
            jdbc.update("INSERT INTO expert_edit_item(member_id, edit_item, created_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                    id, item);
        }
    }

    // minutesAgo가 작을수록 최신
    private void image(long id, String key, String specialty, int minutesAgo) {
        Timestamp createdAt = Timestamp.valueOf(BASE_TIME.minusMinutes(minutesAgo));
        jdbc.update("INSERT INTO expert_image(member_id, image_key, specialty, created_at, updated_at) "
                + "VALUES (?, ?, ?, ?, ?)", id, key, specialty, createdAt, createdAt);
    }

    private ResultActions recommend(Map<String, String> params) throws Exception {
        MockHttpServletRequestBuilder request = get(PATH).header("Authorization", authorization);
        params.forEach(request::param);
        return mvc.perform(request);
    }

    private static Map<String, String> shooting(long photoStyleId, long regionCode) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("serviceType", "SHOOTING");
        params.put("photoStyleId", String.valueOf(photoStyleId));
        params.put("regionCode", String.valueOf(regionCode));
        return params;
    }

    private static Map<String, String> editing(String editItems) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("serviceType", "EDITING");
        params.put("editItems", editItems);
        return params;
    }

    @Test
    void shootingRanksByStyleAndRegionScoreThenRatingReviewsAndId() throws Exception {
        // 본인은 같은 조건이어도 제외
        expertOf(REQUESTER, 5.0, 100, "SHOOTING");
        linkStyle(REQUESTER, 11);
        linkRegion(REQUESTER, MAPO);

        shootingExpert(10, 4.0, 5, 11, MAPO);       // 30 + 20
        shootingExpert(19, 4.5, 10, 11, MAPO);      // 50, 별점 높음
        shootingExpert(20, 4.5, 30, 11, MAPO);      // 50, 별점 같고 리뷰 많음
        shootingExpert(21, 4.0, 5, 11, MAPO);       // 50, 10번과 같아 ID 큰 순
        shootingExpert(11, 5.0, 99, 11, SEODAEMUN); // 30 + 10
        shootingExpert(12, 5.0, 99, 12, MAPO_DONG); // 같은 대분류 15 + 같은 시군구(동) 20
        shootingExpert(13, 5.0, 99, 11, HAEUNDAE);  // 30
        shootingExpert(14, 5.0, 99, 21, SEODAEMUN); // 10
        shootingExpert(15, 5.0, 99, 21, HAEUNDAE);  // 0: 제외
        shootingExpert(16, 5.0, 99, 11, MAPO);      // 닉네임이 공백: 제외
        jdbc.update("UPDATE member SET nickname = '   ' WHERE member_id = 16");
        expert(17, "보정만", 5.0, 99, "EDITING");     // 촬영 분야 없음: 제외
        linkStyle(17, 11);
        linkRegion(17, MAPO);

        recommend(shooting(PORTRAIT, MAPO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.result[*].expertId", contains(20, 19, 21, 10, 11, 12, 13, 14)));
    }

    @Test
    void shootingReturnsCardFieldsWithLatestThreeShootingImages() throws Exception {
        expert(10, "빛담", 4.5, 12, "SHOOTING", "EDITING");
        jdbc.update("UPDATE member SET profile_image = 'profiles/10.jpg' WHERE member_id = 10");
        linkStyle(10, 11);
        linkRegion(10, MAPO);
        image(10, "experts/10/old.jpg", "SHOOTING", 40);
        image(10, "experts/10/third.jpg", "SHOOTING", 30);
        image(10, "experts/10/second.jpg", "SHOOTING", 20);
        image(10, "experts/10/first.jpg", "SHOOTING", 10);
        image(10, "experts/10/editing.jpg", "EDITING", 1);
        shootingExpert(11, 0, 0, 11, SEODAEMUN);

        recommend(shooting(PORTRAIT, MAPO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result", hasSize(2)))
                .andExpect(jsonPath("$.result[0].expertId").value(10))
                .andExpect(jsonPath("$.result[0].nickname").value("빛담"))
                .andExpect(jsonPath("$.result[0].profileImage").value("https://signed.example/profiles/10.jpg"))
                .andExpect(jsonPath("$.result[0].rating").value(4.5))
                .andExpect(jsonPath("$.result[0].reviewCount").value(12))
                .andExpect(jsonPath("$.result[0].basePrice").value(80000))
                .andExpect(jsonPath("$.result[0].portfolioImages", contains(
                        "https://signed.example/experts/10/first.jpg",
                        "https://signed.example/experts/10/second.jpg",
                        "https://signed.example/experts/10/third.jpg")))
                .andExpect(jsonPath("$.result[1].expertId").value(11))
                .andExpect(jsonPath("$.result[1].profileImage").value(nullValue()))
                .andExpect(jsonPath("$.result[1].portfolioImages").isArray())
                .andExpect(jsonPath("$.result[1].portfolioImages").isEmpty());
    }

    @Test
    void sidoWithoutSigunguCountsTheWholeSidoAsTheSameArea() throws Exception {
        shootingExpert(22, 0, 0, 21, SEJONG);    // 30 + 20
        shootingExpert(14, 0, 0, 21, SEODAEMUN); // 30
        shootingExpert(15, 0, 0, 21, HAEUNDAE);  // 30
        shootingExpert(12, 0, 0, 12, MAPO);      // 다른 대분류, 다른 지역: 제외

        recommend(shooting(PET_BIRTHDAY, SEJONG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[*].expertId", contains(22, 15, 14)));
    }

    @Test
    void returnsAtMostTwentyExperts() throws Exception {
        IntStream.rangeClosed(100, 124).forEach(id -> shootingExpert(id, 0, 0, 11, MAPO));

        recommend(shooting(PORTRAIT, MAPO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result", hasSize(20)))
                .andExpect(jsonPath("$.result[0].expertId").value(124));
    }

    @Test
    void returnsAnEmptyArrayWhenNoExpertMatches() throws Exception {
        shootingExpert(15, 5.0, 99, 21, HAEUNDAE);

        recommend(shooting(PORTRAIT, MAPO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").isArray())
                .andExpect(jsonPath("$.result").isEmpty());
    }

    @Test
    void editingRanksByOverlapThenPortfolioRatingReviewsAndId() throws Exception {
        // 본인은 제외
        expertOf(REQUESTER, 5.0, 100, "EDITING");
        editItems(REQUESTER, "SKIN", "COLOR");

        expert(30, "작가30", 4.0, 5, "EDITING");
        editItems(30, "SKIN", "COLOR", "FACE_TYPE");    // 2개 겹침
        expert(34, "작가34", 4.5, 5, "EDITING");
        editItems(34, "SKIN", "COLOR");                 // 2개 겹침, 별점 높음
        expert(31, "작가31", 1.0, 1, "EDITING");
        editItems(31, "COLOR", "RESTORE");              // 1개, 보정 포트폴리오 있음
        image(31, "experts/31/editing.jpg", "EDITING", 1);
        expert(32, "작가32", 5.0, 99, "EDITING");
        editItems(32, "COLOR");                         // 1개, 촬영 포트폴리오만 있음
        image(32, "experts/32/shooting.jpg", "SHOOTING", 1);
        expert(33, "작가33", 0, 0, "EDITING");           // 0개도 포함
        expert(35, "작가35", 0, 0, "EDITING");           // 33과 같아 ID 큰 순
        expert(36, "촬영만", 5.0, 99, "SHOOTING");        // 보정 분야 없음: 제외
        editItems(36, "SKIN", "COLOR");

        recommend(editing("SKIN,COLOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[*].expertId", contains(34, 30, 31, 32, 35, 33)))
                .andExpect(jsonPath("$.result[2].basePrice").value(30000))
                .andExpect(jsonPath("$.result[2].portfolioImages",
                        contains("https://signed.example/experts/31/editing.jpg")))
                .andExpect(jsonPath("$.result[3].portfolioImages").isEmpty());
    }

    @Test
    void editItemsCanAlsoBeRepeatedParameters() throws Exception {
        expert(30, "작가30", 0, 0, "EDITING");
        editItems(30, "BACKGROUND");
        expert(31, "작가31", 0, 0, "EDITING");

        mvc.perform(get(PATH).header("Authorization", authorization).param("serviceType", "EDITING")
                        .param("editItems", "SKIN").param("editItems", "BACKGROUND"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[*].expertId", contains(30, 31)));
    }

    static Stream<Arguments> invalidParameters() {
        return Stream.of(
                Arguments.of(Map.of()),
                Arguments.of(Map.of("serviceType", "SHOOTING_EDITING")),
                Arguments.of(Map.of("serviceType", "SHOOTING", "regionCode", String.valueOf(MAPO))),
                Arguments.of(Map.of("serviceType", "SHOOTING", "photoStyleId", String.valueOf(PORTRAIT))),
                Arguments.of(with(shooting(PORTRAIT, MAPO), "editItems", "SKIN")),
                Arguments.of(shooting(11, MAPO)),
                Arguments.of(shooting(1, MAPO)),
                Arguments.of(shooting(999999, MAPO)),
                Arguments.of(with(shooting(PORTRAIT, MAPO), "photoStyleId", "abc")),
                Arguments.of(shooting(PORTRAIT, SEOUL)),
                Arguments.of(shooting(PORTRAIT, MAPO_DONG)),
                Arguments.of(shooting(PORTRAIT, 1)),
                Arguments.of(Map.of("serviceType", "EDITING")),
                Arguments.of(editing("")),
                Arguments.of(editing("SKIN,SKIN")),
                Arguments.of(editing("SKIN,,COLOR")),
                Arguments.of(editing("UNKNOWN")),
                Arguments.of(editing("skin")),
                Arguments.of(with(editing("SKIN"), "photoStyleId", String.valueOf(PORTRAIT))),
                Arguments.of(with(editing("SKIN"), "regionCode", String.valueOf(MAPO))));
    }

    private static Map<String, String> with(Map<String, String> params, String name, String value) {
        Map<String, String> copy = new LinkedHashMap<>(params);
        copy.put(name, value);
        return copy;
    }

    @ParameterizedTest
    @MethodSource("invalidParameters")
    void rejectsInvalidParameters(Map<String, String> params) throws Exception {
        shootingExpert(10, 0, 0, 11, MAPO);

        recommend(params)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(imageUrlProvider);
    }

    @Test
    void requiresOnboarding() throws Exception {
        jdbc.update("UPDATE member SET onboarded_at = NULL, privacy_agreed_at = NULL WHERE member_id = ?", REQUESTER);

        recommend(editing("SKIN"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ONBOARDING_REQUIRED"));
        verifyNoInteractions(imageUrlProvider);
    }

    @Test
    void missingMemberMustLogInAgain() throws Exception {
        jdbc.update("DELETE FROM member WHERE member_id = ?", REQUESTER);

        recommend(editing("SKIN"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        verifyNoInteractions(imageUrlProvider);
    }

    @Test
    void requiresLogin() throws Exception {
        mvc.perform(get(PATH).param("serviceType", "EDITING").param("editItems", "SKIN"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(imageUrlProvider);
    }
}
