package cloud.picon.backend.domain.expert;

import cloud.picon.backend.global.jwt.JwtProvider;
import cloud.picon.backend.global.s3.S3ImageUrlProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties =
        "spring.datasource.url=jdbc:h2:mem:expert-taste-recommendation-test;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=MEMBER")
@ActiveProfiles("test")
@AutoConfigureMockMvc
class ExpertTasteRecommendationIntegrationTest {

    private static final String PATH = "/api/experts/recommendations";

    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired JwtProvider jwtProvider;
    @MockitoBean S3ImageUrlProvider imageUrlProvider;

    @BeforeEach
    void setUp() {
        jdbc.update("UPDATE photo_style SET upper_photo_style_id = NULL WHERE upper_photo_style_id IS NOT NULL");
        for (String table : new String[]{"favorite", "expert_image", "expert_region", "expert_photo_style",
                "expert_specialty", "expert", "photo_style", "region", "member_mood", "member"}) {
            jdbc.update("DELETE FROM " + table);
        }
        // 전문가: 1 촬영(4.9), 2 보정(4.8), 3 촬영+보정(4.5), 4 촬영(4.7)
        expert(1, "촬영만", "4.9", "SHOOTING");
        expert(2, "보정만", "4.8", "EDITING");
        expert(3, "둘다", "4.5", "SHOOTING", "EDITING");
        expert(4, "촬영둘째", "4.7", "SHOOTING");
        // 회원: 90 촬영, 91 보정, 92 둘 다, 93 온보딩 전, 94 개인정보 동의 없음
        viewer(90, "SHOOTING", true, true);
        viewer(91, "EDITING", true, true);
        viewer(92, "SHOOTING_EDITING", true, true);
        viewer(93, null, false, false);
        viewer(94, "SHOOTING", true, false);
        when(imageUrlProvider.getImageUrl(anyString()))
                .thenAnswer(invocation -> "https://signed.example/" + invocation.getArgument(0));
    }

    @Test
    void recommendsShootingExpertsByRatingForShootingMember() throws Exception {
        mvc.perform(get(PATH).header("Authorization", bearer(90)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[*].expertId", contains(1, 4, 3)));
    }

    @Test
    void recommendsEditingExpertsByRatingForEditingMember() throws Exception {
        mvc.perform(get(PATH).header("Authorization", bearer(91)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[*].expertId", contains(2, 3)));
    }

    @Test
    void doesNotLimitSpecialtyForShootingAndEditingMember() throws Exception {
        mvc.perform(get(PATH).header("Authorization", bearer(92)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[*].expertId", contains(1, 2, 4, 3)));
    }

    @Test
    void limitsResultsToSize() throws Exception {
        mvc.perform(get(PATH).param("size", "2").header("Authorization", bearer(92)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[*].expertId", contains(1, 2)));
    }

    @Test
    void returnsEmptyListWhenNoExpertMatches() throws Exception {
        jdbc.update("DELETE FROM expert_specialty WHERE name = 'EDITING'");
        mvc.perform(get(PATH).header("Authorization", bearer(91)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result", empty()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "21", "-1"})
    void rejectsSizeOutOfRange(String size) throws Exception {
        mvc.perform(get(PATH).param("size", size).header("Authorization", bearer(90)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @ParameterizedTest
    @ValueSource(longs = {93, 94})
    void rejectsMemberWithoutOnboarding(long memberId) throws Exception {
        mvc.perform(get(PATH).header("Authorization", bearer(memberId)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ONBOARDING_REQUIRED"));
    }

    @Test
    void rejectsMissingTokenAndUnknownMember() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(get(PATH).header("Authorization", bearer(999)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    private String bearer(long memberId) {
        return "Bearer " + jwtProvider.createAccessToken(memberId);
    }

    private void expert(long id, String nickname, String rating, String... specialties) {
        jdbc.update("INSERT INTO member(member_id, nickname, created_at, updated_at) VALUES (?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                id, nickname);
        jdbc.update("""
                INSERT INTO expert(member_id, career_years, avg_rating, review_count, created_at, updated_at)
                VALUES (?, 3, ?, 10, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, rating);
        for (String specialty : specialties) {
            jdbc.update("""
                    INSERT INTO expert_specialty(member_id, name, base_price, created_at, updated_at)
                    VALUES (?, ?, 50000, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    """, id, specialty);
        }
    }

    private void viewer(long id, String serviceType, boolean onboarded, boolean privacyAgreed) {
        jdbc.update("""
                INSERT INTO member(member_id, nickname, service_type, onboarded_at, privacy_agreed_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, "viewer" + id, serviceType,
                onboarded ? java.sql.Timestamp.valueOf("2026-12-01 00:00:00") : null,
                privacyAgreed ? java.sql.Timestamp.valueOf("2026-12-01 00:00:00") : null);
    }
}
