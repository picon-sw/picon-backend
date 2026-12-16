package cloud.picon.backend.domain.request;

import cloud.picon.backend.global.jwt.JwtProvider;
import cloud.picon.backend.global.s3.S3ObjectReader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 엔티티의 `request`는 Hibernate가 따옴표로 소문자 테이블을 만들어서, JDBC로 직접 조회할 때 이름이 맞도록 소문자 기준 DB를 씀
@SpringBootTest(properties =
        "spring.datasource.url=jdbc:h2:mem:request-create-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;NON_KEYWORDS=MEMBER")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RequestCreateIntegrationTest {

    private static final String PATH = "/api/requests";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    // 다른 테스트의 데이터와 겹치지 않는 ID
    private static final long REQUESTER = 9101;
    private static final long BOTH_EXPERT = 9201;
    private static final long SHOOTING_EXPERT = 9202;
    private static final long EDITING_EXPERT = 9203;
    private static final long HIDDEN_EXPERT = 9204;
    private static final long TOP_STYLE = 801;
    private static final long MIDDLE_STYLE = 811;
    private static final long LEAF_STYLE = 81101;
    private static final long SIDO = 9900000000L;
    private static final long SIGUNGU = 9901000000L;
    private static final long DONG = 9901010000L;
    private static final long SIDO_WITHOUT_SIGUNGU = 9800000000L;

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtProvider jwtProvider;
    @MockitoBean S3ObjectReader objectReader;

    private String authorization;

    @BeforeEach
    void setUp() {
        cleanUp();
        insertMember(REQUESTER, "의뢰인", true);
        insertExpert(BOTH_EXPERT, "촬영보정작가", "SHOOTING", "EDITING");
        insertExpert(SHOOTING_EXPERT, "촬영작가", "SHOOTING");
        insertExpert(EDITING_EXPERT, "보정작가", "EDITING");
        insertExpert(HIDDEN_EXPERT, "   ", "SHOOTING");
        jdbc.update("INSERT INTO photo_style(photo_style_id, name, upper_photo_style_id) VALUES (?, '테스트대분류', NULL)", TOP_STYLE);
        jdbc.update("INSERT INTO photo_style(photo_style_id, name, upper_photo_style_id) VALUES (?, '테스트중분류', ?)", MIDDLE_STYLE, TOP_STYLE);
        jdbc.update("INSERT INTO photo_style(photo_style_id, name, upper_photo_style_id) VALUES (?, '테스트소분류', ?)", LEAF_STYLE, MIDDLE_STYLE);
        insertRegion(SIDO, "테스트도", null, null);
        insertRegion(SIGUNGU, "테스트도", "가군", null);
        insertRegion(DONG, "테스트도", "가군", "나동");
        insertRegion(SIDO_WITHOUT_SIGUNGU, "세종테스트시", null, null);
        when(objectReader.exists(anyString())).thenReturn(true);
        authorization = "Bearer " + jwtProvider.createAccessToken(REQUESTER);
    }

    @AfterEach
    void cleanUp() {
        String requests = "(SELECT request_id FROM `request` WHERE member_id = " + REQUESTER + ")";
        for (String table : new String[]{"request_recipient", "request_image", "request_edit_item", "request_mood"}) {
            jdbc.update("DELETE FROM " + table + " WHERE request_id IN " + requests);
        }
        jdbc.update("DELETE FROM `request` WHERE member_id = ?", REQUESTER);
        String people = "(" + REQUESTER + ", " + BOTH_EXPERT + ", " + SHOOTING_EXPERT + ", " + EDITING_EXPERT + ", "
                + HIDDEN_EXPERT + ")";
        jdbc.update("DELETE FROM expert_specialty WHERE member_id IN " + people);
        jdbc.update("DELETE FROM expert WHERE member_id IN " + people);
        jdbc.update("DELETE FROM member WHERE member_id IN " + people);
        jdbc.update("DELETE FROM photo_style WHERE photo_style_id = ?", LEAF_STYLE);
        jdbc.update("DELETE FROM photo_style WHERE photo_style_id = ?", MIDDLE_STYLE);
        jdbc.update("DELETE FROM photo_style WHERE photo_style_id = ?", TOP_STYLE);
        jdbc.update("DELETE FROM region WHERE region_code IN (?, ?, ?, ?)", DONG, SIGUNGU, SIDO, SIDO_WITHOUT_SIGUNGU);
    }

    private void insertMember(long id, String nickname, boolean onboarded) {
        String agreedAt = onboarded ? "CURRENT_TIMESTAMP" : "NULL";
        jdbc.update("INSERT INTO member(member_id, nickname, terms_agreed_at, privacy_agreed_at, onboarded_at, "
                + "created_at, updated_at) VALUES (?, ?, " + agreedAt + ", " + agreedAt + ", " + agreedAt
                + ", CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", id, nickname);
    }

    private void insertExpert(long id, String nickname, String... specialties) {
        insertMember(id, nickname, true);
        jdbc.update("INSERT INTO expert(member_id, created_at, updated_at) VALUES (?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", id);
        for (int i = 0; i < specialties.length; i++) {
            // 다른 테스트가 남긴 행과 겹치지 않게 ID를 직접 지정
            jdbc.update("INSERT INTO expert_specialty(expert_specialty_id, member_id, name, base_price, created_at, "
                            + "updated_at) VALUES (?, ?, ?, 50000, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                    id * 10 + i, id, specialties[i]);
        }
    }

    private void insertRegion(long code, String first, String second, String third) {
        jdbc.update("INSERT INTO region(region_code, first_depth, second_depth, third_depth) VALUES (?, ?, ?, ?)",
                code, first, second, third);
    }

    private static String key(long memberId) {
        return "requests/" + memberId + "/" + UUID.randomUUID() + ".jpg";
    }

    private static String nextWeek() {
        return LocalDate.now(ZoneId.of("Asia/Seoul")).plusDays(7).toString();
    }

    private static Map<String, Object> shooting() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("serviceType", "SHOOTING");
        body.put("title", "경의선책거리 스냅");
        body.put("expertIds", List.of(BOTH_EXPERT, SHOOTING_EXPERT));
        body.put("photoStyleId", LEAF_STYLE);
        body.put("regionCode", SIGUNGU);
        body.put("locationDetail", "경의선책거리");
        body.put("preferredDate", nextWeek());
        body.put("preferredTime", "14:00");
        body.put("peopleCount", 3);
        body.put("budgetRange", "FROM_50K_TO_100K");
        return body;
    }

    private static Map<String, Object> editing() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("serviceType", "EDITING");
        body.put("title", "보정 요청 2장");
        body.put("expertIds", List.of(BOTH_EXPERT, EDITING_EXPERT));
        body.put("editIntensity", "MEDIUM");
        body.put("editItems", List.of("SKIN", "COLOR"));
        body.put("toEditImageKeys", List.of(key(REQUESTER), key(REQUESTER)));
        return body;
    }

    private ResultActions create(Map<String, Object> body) throws Exception {
        return mvc.perform(post(PATH).header("Authorization", authorization).contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(body)));
    }

    private void assertRejected(Map<String, Object> body) throws Exception {
        create(body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        assertThat(requestCount()).isZero();
        verifyNoInteractions(objectReader);
    }

    private int requestCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM `request` WHERE member_id = ?", Integer.class, REQUESTER);
    }

    private long createdId(ResultActions result) throws Exception {
        String content = result.andReturn().getResponse().getContentAsString();
        return JSON.readTree(content).path("result").path("requestId").asLong();
    }

    @Test
    void createsShootingRequestWithImageMoodsAndRecipients() throws Exception {
        String reference = key(REQUESTER);
        Map<String, Object> body = shooting();
        body.put("title", "  경의선책거리 스냅  ");
        body.put("requirement", "  친구들과 자연스럽게 찍고 싶어요.  ");
        body.put("locationDetail", " 경의선책거리 ");
        body.put("referenceImageKey", reference);
        body.put("moods", List.of("BRIGHT", "NATURAL"));

        long id = createdId(create(body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("CREATED"))
                .andExpect(jsonPath("$.result.requestId").isNumber()));

        Map<String, Object> saved = jdbc.queryForMap("SELECT * FROM `request` WHERE request_id = ?", id);
        assertThat(saved.get("SERVICE_TYPE")).isEqualTo("SHOOTING");
        assertThat(saved.get("TITLE")).isEqualTo("경의선책거리 스냅");
        assertThat(saved.get("REQUIREMENT")).isEqualTo("친구들과 자연스럽게 찍고 싶어요.");
        assertThat(((Number) saved.get("PHOTO_STYLE_ID")).longValue()).isEqualTo(LEAF_STYLE);
        assertThat(((Number) saved.get("REGION_CODE")).longValue()).isEqualTo(SIGUNGU);
        assertThat(saved.get("LOCATION_DETAIL")).isEqualTo("경의선책거리");
        assertThat(saved.get("PREFERRED_DATE").toString()).isEqualTo(nextWeek());
        assertThat(saved.get("PREFERRED_TIME").toString()).startsWith("14:00");
        assertThat(((Number) saved.get("PEOPLE_COUNT")).intValue()).isEqualTo(3);
        assertThat(saved.get("BUDGET_RANGE")).isEqualTo("FROM_50K_TO_100K");
        assertThat(saved.get("EDIT_INTENSITY")).isNull();
        assertThat(saved.get("STATUS")).isEqualTo("REQUESTED");

        assertThat(jdbc.queryForList("SELECT CONCAT(image_type, ':', image_key) FROM request_image WHERE request_id = ?",
                String.class, id)).containsExactly("REFERENCE:" + reference);
        assertThat(jdbc.queryForList("SELECT mood FROM request_mood WHERE request_id = ? ORDER BY mood",
                String.class, id)).containsExactly("BRIGHT", "NATURAL");
        assertThat(jdbc.queryForList("SELECT CONCAT(member_id, ':', status) FROM request_recipient WHERE request_id = ? "
                + "ORDER BY member_id", String.class, id))
                .containsExactly(BOTH_EXPERT + ":PENDING", SHOOTING_EXPERT + ":PENDING");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM request_edit_item WHERE request_id = ?", Integer.class, id))
                .isZero();
        verify(objectReader).exists(reference);
    }

    @Test
    void createsEditingRequestWithImagesItemsAndRecipients() throws Exception {
        String reference = key(REQUESTER);
        Map<String, Object> body = editing();
        body.put("referenceImageKey", reference);
        @SuppressWarnings("unchecked")
        List<String> toEdit = (List<String>) body.get("toEditImageKeys");

        long id = createdId(create(body).andExpect(status().isCreated()));

        Map<String, Object> saved = jdbc.queryForMap("SELECT * FROM `request` WHERE request_id = ?", id);
        assertThat(saved.get("SERVICE_TYPE")).isEqualTo("EDITING");
        assertThat(saved.get("EDIT_INTENSITY")).isEqualTo("MEDIUM");
        assertThat(saved.get("REQUIREMENT")).isNull();
        for (String column : new String[]{"PHOTO_STYLE_ID", "REGION_CODE", "LOCATION_DETAIL", "PREFERRED_DATE",
                "PREFERRED_TIME", "PEOPLE_COUNT", "BUDGET_RANGE"}) {
            assertThat(saved.get(column)).as(column).isNull();
        }
        assertThat(jdbc.queryForList("SELECT CONCAT(image_type, ':', image_key) FROM request_image WHERE request_id = ?",
                String.class, id)).containsExactlyInAnyOrder("REFERENCE:" + reference,
                "TO_EDIT:" + toEdit.get(0), "TO_EDIT:" + toEdit.get(1));
        assertThat(jdbc.queryForList("SELECT edit_item FROM request_edit_item WHERE request_id = ? ORDER BY edit_item",
                String.class, id)).containsExactly("COLOR", "SKIN");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM request_mood WHERE request_id = ?", Integer.class, id))
                .isZero();
        assertThat(jdbc.queryForList("SELECT member_id FROM request_recipient WHERE request_id = ? ORDER BY member_id",
                Long.class, id)).containsExactly(BOTH_EXPERT, EDITING_EXPERT);
        verify(objectReader, times(3)).exists(anyString());
    }

    @Test
    void acceptsSidoWithoutSigunguLikeSejong() throws Exception {
        Map<String, Object> body = shooting();
        body.put("regionCode", SIDO_WITHOUT_SIGUNGU);

        create(body).andExpect(status().isCreated());
    }

    @ParameterizedTest
    @ValueSource(strings = {"editIntensity", "editItems", "toEditImageKeys"})
    void shootingRejectsEditingValues(String field) throws Exception {
        Map<String, Object> body = shooting();
        body.put(field, switch (field) {
            case "editIntensity" -> "LOW";
            case "editItems" -> List.of("SKIN");
            default -> List.of(key(REQUESTER));
        });
        assertRejected(body);
    }

    @ParameterizedTest
    @ValueSource(strings = {"photoStyleId", "regionCode", "locationDetail", "preferredDate", "preferredTime",
            "peopleCount", "budgetRange", "moods"})
    void editingRejectsShootingValues(String field) throws Exception {
        Map<String, Object> body = editing();
        body.put(field, field.equals("moods") ? List.of("BRIGHT") : shooting().get(field));
        assertRejected(body);
    }

    @ParameterizedTest
    @ValueSource(strings = {"photoStyleId", "regionCode", "locationDetail", "preferredDate", "preferredTime",
            "peopleCount", "budgetRange"})
    void shootingRequiresItsValues(String field) throws Exception {
        Map<String, Object> body = shooting();
        body.remove(field);
        assertRejected(body);
    }

    @ParameterizedTest
    @ValueSource(strings = {"editIntensity", "editItems", "toEditImageKeys"})
    void editingRequiresItsValues(String field) throws Exception {
        Map<String, Object> body = editing();
        body.put(field, field.equals("editIntensity") ? null : List.of());
        assertRejected(body);
    }

    static Stream<Arguments> invalidShootingValues() {
        return Stream.of(
                Arguments.of("photoStyleId", MIDDLE_STYLE),
                Arguments.of("photoStyleId", TOP_STYLE),
                Arguments.of("photoStyleId", 999999),
                Arguments.of("regionCode", SIDO),
                Arguments.of("regionCode", DONG),
                Arguments.of("regionCode", 1),
                Arguments.of("locationDetail", "   "),
                Arguments.of("locationDetail", "가".repeat(101)),
                Arguments.of("preferredDate", LocalDate.now(ZoneId.of("Asia/Seoul")).minusDays(1).toString()),
                Arguments.of("preferredDate", "2026/12/20"),
                Arguments.of("preferredTime", "14:00:00"),
                Arguments.of("preferredTime", "25:00"),
                Arguments.of("peopleCount", 0),
                Arguments.of("peopleCount", 21),
                Arguments.of("budgetRange", "CHEAP"),
                Arguments.of("moods", List.of("BRIGHT", "NATURAL", "CALM", "DREAMY")),
                Arguments.of("moods", List.of("BRIGHT", "BRIGHT")),
                Arguments.of("moods", List.of("UNKNOWN")));
    }

    @ParameterizedTest
    @MethodSource("invalidShootingValues")
    void rejectsInvalidShootingValues(String field, Object value) throws Exception {
        Map<String, Object> body = shooting();
        body.put(field, value);
        assertRejected(body);
    }

    static Stream<Arguments> invalidCommonValues() {
        return Stream.of(
                Arguments.of("serviceType", "SHOOTING_EDITING"),
                Arguments.of("title", "   "),
                Arguments.of("title", "가".repeat(101)),
                Arguments.of("requirement", "가".repeat(501)),
                Arguments.of("expertIds", List.of()),
                Arguments.of("expertIds", List.of(BOTH_EXPERT, BOTH_EXPERT)),
                Arguments.of("expertIds", List.of(BOTH_EXPERT, REQUESTER)),
                Arguments.of("expertIds", List.of(1, 2, 3, 4, 5, 6)));
    }

    @ParameterizedTest
    @MethodSource("invalidCommonValues")
    void rejectsInvalidCommonValues(String field, Object value) throws Exception {
        Map<String, Object> body = shooting();
        body.put(field, value);
        assertRejected(body);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "requests/9102/123e4567-e89b-12d3-a456-426614174000.jpg",
            "requests/9101/../9102/123e4567-e89b-12d3-a456-426614174000.jpg",
            "requests/9101/photo.jpg",
            "requests/9101/123e4567-e89b-12d3-a456-426614174000.gif"
    })
    void rejectsImageKeysNotIssuedToTheMember(String reference) throws Exception {
        Map<String, Object> body = shooting();
        body.put("referenceImageKey", reference);
        assertRejected(body);
    }

    @Test
    void rejectsSameImageKeyTwiceInOneRequest() throws Exception {
        String shared = key(REQUESTER);
        Map<String, Object> sameAsReference = editing();
        sameAsReference.put("referenceImageKey", shared);
        sameAsReference.put("toEditImageKeys", List.of(shared));
        assertRejected(sameAsReference);

        Map<String, Object> duplicatedToEdit = editing();
        duplicatedToEdit.put("toEditImageKeys", List.of(shared, shared));
        assertRejected(duplicatedToEdit);
    }

    @Test
    void rejectsImageKeyAlreadyUsedByAnotherRequest() throws Exception {
        String reference = key(REQUESTER);
        Map<String, Object> first = shooting();
        first.put("referenceImageKey", reference);
        create(first).andExpect(status().isCreated());

        Map<String, Object> second = shooting();
        second.put("referenceImageKey", reference);
        create(second).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        assertThat(requestCount()).isEqualTo(1);
    }

    static Stream<Arguments> unavailableExperts() {
        return Stream.of(
                Arguments.of("SHOOTING", List.of(EDITING_EXPERT)),
                Arguments.of("SHOOTING", List.of(BOTH_EXPERT, EDITING_EXPERT)),
                Arguments.of("SHOOTING", List.of(HIDDEN_EXPERT)),
                Arguments.of("SHOOTING", List.of(999999)),
                Arguments.of("EDITING", List.of(SHOOTING_EXPERT)));
    }

    @ParameterizedTest
    @MethodSource("unavailableExperts")
    void rejectsExpertsWhoCannotReceiveTheRequest(String serviceType, List<?> expertIds) throws Exception {
        Map<String, Object> body = serviceType.equals("SHOOTING") ? shooting() : editing();
        body.put("expertIds", expertIds);

        create(body).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EXPERT_NOT_FOUND"));
        assertThat(requestCount()).isZero();
        verifyNoInteractions(objectReader);
    }

    @Test
    void checksAllEditingImagesConcurrently() throws Exception {
        List<String> toEdit = Stream.generate(() -> key(REQUESTER)).limit(30).toList();
        Map<String, Object> body = editing();
        body.put("toEditImageKeys", toEdit);
        // 30개 확인이 모두 동시에 들어와야 풀리는 대기. 차례로 확인하면 첫 확인이 5초 뒤 false를 돌려줌
        CountDownLatch allArrived = new CountDownLatch(toEdit.size());
        when(objectReader.exists(anyString())).thenAnswer(invocation -> {
            allArrived.countDown();
            return allArrived.await(5, TimeUnit.SECONDS);
        });

        create(body).andExpect(status().isCreated());

        verify(objectReader, times(30)).exists(anyString());
    }

    @Test
    void rejectsImageThatWasNotUploaded() throws Exception {
        String missing = key(REQUESTER);
        when(objectReader.exists(missing)).thenReturn(false);
        Map<String, Object> body = editing();
        body.put("referenceImageKey", missing);

        create(body).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
        assertThat(requestCount()).isZero();
    }

    @Test
    void requiresOnboarding() throws Exception {
        jdbc.update("UPDATE member SET onboarded_at = NULL, privacy_agreed_at = NULL WHERE member_id = ?", REQUESTER);

        create(shooting()).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ONBOARDING_REQUIRED"));
        assertThat(requestCount()).isZero();
        verifyNoInteractions(objectReader);
    }

    @Test
    void missingMemberMustLogInAgain() throws Exception {
        jdbc.update("DELETE FROM member WHERE member_id = ?", REQUESTER);

        create(shooting()).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        verifyNoInteractions(objectReader);
    }

    @Test
    void requiresLogin() throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(shooting())))
                .andExpect(status().isUnauthorized());
        assertThat(requestCount()).isZero();
        verifyNoInteractions(objectReader);
    }
}
