package cloud.picon.backend.domain.expert;

import cloud.picon.backend.global.jwt.JwtProvider;
import cloud.picon.backend.global.s3.S3ImageUrlProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

import java.time.Instant;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "springdoc.api-docs.enabled=true",
        "app.swagger.username=swagger-test",
        "app.swagger.password=swagger-test"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PortfolioImageIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtProvider jwtProvider;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean S3ImageUrlProvider imageUrlProvider;

    private String authorization;

    @BeforeEach
    void setUp() {
        cleanUp();
        for (int id = 1; id <= 5; id++) {
            String nickname = switch (id) {
                case 3 -> null;
                case 4 -> "   ";
                default -> "expert" + id;
            };
            jdbc.update("INSERT INTO member(member_id, nickname, created_at, updated_at) VALUES (?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                    id, nickname);
            if (id != 2) {
                jdbc.update("INSERT INTO expert(member_id, created_at, updated_at) VALUES (?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", id);
            }
        }
        insertImage(101, 1, "SHOOTING", "2026-01-01 10:00:00");
        insertImage(102, 1, "EDITING", "2026-01-02 10:00:00");
        insertImage(103, 1, "SHOOTING", "2026-01-02 10:00:00");
        insertImage(104, 2, "SHOOTING", "2026-01-03 10:00:00");
        insertImage(105, 3, "SHOOTING", "2026-01-03 10:00:00");
        insertImage(106, 4, "SHOOTING", "2026-01-03 10:00:00");
        insertImage(107, 5, "EDITING", "2026-01-01 09:00:00");
        when(imageUrlProvider.getImageUrl(anyString())).thenAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return "https://signed.example/" + call.getArgument(0);
        });
        authorization = "Bearer " + jwtProvider.createAccessToken(1L);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM expert_image");
        jdbc.update("DELETE FROM expert_photo_style");
        jdbc.update("UPDATE photo_style SET upper_photo_style_id = NULL");
        jdbc.update("DELETE FROM photo_style");
        jdbc.update("DELETE FROM expert");
        jdbc.update("DELETE FROM member");
    }

    @Test
    void signsEachDistinctProfileKeyOncePerRequestAndPreservesPortfolioUrls() throws Exception {
        setProfile(1, "profiles/first.jpg");
        setProfile(5, "profiles/second.jpg");
        for (int request = 0; request < 2; request++) {
            mvc.perform(get("/api/portfolio-images").header("Authorization", authorization))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.result.content[*].imageId", contains(103, 102, 101, 107)))
                    .andExpect(jsonPath("$.result.content[*].expertProfileImageUrl", contains(
                            "https://signed.example/profiles/first.jpg", "https://signed.example/profiles/first.jpg",
                            "https://signed.example/profiles/first.jpg", "https://signed.example/profiles/second.jpg")))
                    .andExpect(jsonPath("$.result.content[0].imageUrl")
                            .value("https://signed.example/portfolio/103.jpg"))
                    .andExpect(jsonPath("$.result.totalElements").value(4));
        }
        verify(imageUrlProvider, times(2)).getImageUrl("profiles/first.jpg");
        verify(imageUrlProvider, times(2)).getImageUrl("profiles/second.jpg");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "\u2003\u3000"})
    void missingProfileIsExplicitJsonNull(String profileKey) throws Exception {
        setProfile(1, profileKey);
        mvc.perform(get("/api/portfolio-images?size=1").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[0].expertProfileImageUrl").hasJsonPath())
                .andExpect(jsonPath("$.result.content[0].expertProfileImageUrl").value(nullValue()));
        verify(imageUrlProvider).getImageUrl("portfolio/103.jpg");
        verifyNoMoreInteractions(imageUrlProvider);
    }

    @ParameterizedTest
    @ValueSource(strings = {" https://legacy.example/profile.jpg ", "//legacy.example/profile.jpg"})
    void rejectsAnyUrlShapedProfileBeforeSigning(String profileKey) throws Exception {
        setProfile(1, "profiles/valid.jpg");
        setProfile(5, profileKey);
        mvc.perform(get("/api/portfolio-images").header("Authorization", authorization))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        verifyNoInteractions(imageUrlProvider);
    }

    @Test
    void profileSigningFailureReturnsInternalError() throws Exception {
        setProfile(1, "profiles/failing.jpg");
        when(imageUrlProvider.getImageUrl("profiles/failing.jpg"))
                .thenThrow(new IllegalStateException("signing failed"));
        mvc.perform(get("/api/portfolio-images").header("Authorization", authorization))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        verify(imageUrlProvider).getImageUrl("profiles/failing.jpg");
    }

    @Test
    void openApiDocumentsNullableProfileUrlInsidePortfolioCard() throws Exception {
        var response = mvc.perform(get("/api/v3/api-docs").with(httpBasic("swagger-test", "swagger-test")))
                .andExpect(status().isOk()).andReturn().getResponse();
        JsonNode document = new JsonMapper().readTree(response.getContentAsByteArray());
        JsonNode responseSchema = document.path("paths").path("/api/portfolio-images").path("get")
                .path("responses").path("200").path("content").iterator().next().path("schema");
        JsonNode pageSchema = resolveSchema(document, resolveSchema(document, responseSchema).path("properties").path("result"));
        JsonNode cardSchema = resolveSchema(document, pageSchema.path("properties").path("content").path("items"));
        JsonNode field = cardSchema.path("properties").path("expertProfileImageUrl");
        assertThat(field.isMissingNode()).isFalse();
        if (field.path("type").isArray()) {
            assertThat(field.path("type").valueStream().map(JsonNode::asText)).contains("string", "null");
        } else {
            assertThat(field.path("type").asText()).isEqualTo("string");
            assertThat(field.path("nullable").asBoolean()).isTrue();
        }
    }

    private static JsonNode resolveSchema(JsonNode document, JsonNode schema) {
        String reference = schema.path("$ref").asText("");
        return reference.startsWith("#/") ? document.at(reference.substring(1)) : schema;
    }

    private void setProfile(int memberId, String profileKey) {
        jdbc.update("UPDATE member SET profile_image = ? WHERE member_id = ?", profileKey, memberId);
    }

    private void insertImage(long id, long memberId, String specialty, String createdAt) {
        jdbc.update("INSERT INTO expert_image(expert_image_id, member_id, image_key, specialty, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?)",
                id, memberId, "portfolio/" + id + ".jpg", specialty, createdAt, createdAt);
    }

    private void insertStyle(long id, Long parentId) {
        jdbc.update("INSERT INTO photo_style(photo_style_id, name, upper_photo_style_id) VALUES (?, ?, ?)",
                id, "style-" + id, parentId);
    }

    private void registerStyle(long expertId, long styleId) {
        jdbc.update("INSERT INTO expert_photo_style(member_id, photo_style_id, created_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                expertId, styleId);
    }

    private void setUpStyleMatches() {
        insertStyle(201, null);
        insertStyle(202, 201L);
        insertStyle(203, 202L);
        insertStyle(204, 201L);
        insertStyle(205, 204L);
        insertStyle(206, 202L);
        registerStyle(1, 203);
        registerStyle(1, 202);
        registerStyle(3, 203);
        registerStyle(4, 202);
        // Leaf only, parent only, sibling middle only, other leaf only, root only.
        long[] styles = {203, 202, 204, 205, 201};
        for (int i = 0; i < styles.length; i++) {
            int expertId = 6 + i;
            jdbc.update("INSERT INTO member(member_id, nickname, created_at, updated_at) VALUES (?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                    expertId, "expert" + expertId);
            jdbc.update("INSERT INTO expert(member_id, created_at, updated_at) VALUES (?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                    expertId);
            registerStyle(expertId, styles[i]);
            insertImage(108 + i, expertId, "SHOOTING", "2026-01-02 10:00:00");
        }
    }

    @Test
    void leafMatchesDirectAndParentRegistrationsWithStablePagesAndNoDuplicates() throws Exception {
        setUpStyleMatches();
        for (int page = 0; page < 2; page++) {
            var expectedIds = page == 0 ? contains(109, 108) : contains(103, 101);
            mvc.perform(get("/api/portfolio-images?photoStyleId=203&specialty=SHOOTING&size=2&page=" + page)
                            .header("Authorization", authorization))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.result.content[*].imageId", expectedIds))
                    .andExpect(jsonPath("$.result.totalElements").value(4))
                    .andExpect(jsonPath("$.result.totalPages").value(2))
                    .andExpect(jsonPath("$.result.last").value(page == 1));
        }
        mvc.perform(get("/api/portfolio-images?photoStyleId=203&specialty=EDITING")
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].imageId", contains(102)))
                .andExpect(jsonPath("$.result.totalElements").value(1));
    }

    @Test
    void middleMatchesDirectRegistrationsAndReusesProfileSignature() throws Exception {
        setUpStyleMatches();
        setProfile(1, "profiles/first.jpg");
        mvc.perform(get("/api/portfolio-images?photoStyleId=202").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].imageId", contains(109, 103, 102, 101)))
                .andExpect(jsonPath("$.result.content[1].expertProfileImageUrl")
                        .value("https://signed.example/profiles/first.jpg"))
                .andExpect(jsonPath("$.result.content[1].imageUrl").value("https://signed.example/portfolio/103.jpg"))
                .andExpect(jsonPath("$.result.totalElements").value(4));
        verify(imageUrlProvider).getImageUrl("profiles/first.jpg");
    }

    @ParameterizedTest
    @CsvSource({"204,0,0", "203,100,1", "203,2147483647,1"})
    void emptyFilteredPageCountsOnlyMatchingImagesAndDoesNotSign(long style, int page, int total) throws Exception {
        setUpStyleMatches();
        mvc.perform(get("/api/portfolio-images?specialty=EDITING&photoStyleId=" + style + "&page=" + page)
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content").isEmpty())
                .andExpect(jsonPath("$.result.totalElements").value(total))
                .andExpect(jsonPath("$.result.last").value(true));
        verifyNoInteractions(imageUrlProvider);
    }

    @ParameterizedTest
    @ValueSource(strings = {"201", "207", "999", "-1", "0", "portrait", "", " ", "2 02", "0xCA",
            "9223372036854775808"})
    void rejectsInvalidStyleIds(String value) throws Exception {
        setUpStyleMatches();
        insertStyle(207, 203L);
        mvc.perform(get("/api/portfolio-images").param("photoStyleId", value).header("Authorization", authorization))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(imageUrlProvider);
    }

    @ParameterizedTest
    @ValueSource(strings = {"202", "203"})
    void rejectsRepeatedStyleEvenWhenBothValuesAreValid(String secondStyle) throws Exception {
        setUpStyleMatches();
        mvc.perform(get("/api/portfolio-images").queryParam("photoStyleId", "202", secondStyle)
                        .header("Authorization", authorization))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(imageUrlProvider);
    }

    @ParameterizedTest
    @ValueSource(strings = {"photoStyleId[]=202", "photoStyleId[]=202&photoStyleId[]=203",
            "photoStyleId=202&photoStyleId[]=203", "photoStyleId[]="})
    void rejectsArrayStyleParameter(String query) throws Exception {
        setUpStyleMatches();
        mvc.perform(get("/api/portfolio-images?" + query).header("Authorization", authorization))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(imageUrlProvider);
    }

    @Test
    void openApiDocumentsOptionalInt64StyleFilter() throws Exception {
        var response = mvc.perform(get("/api/v3/api-docs").with(httpBasic("swagger-test", "swagger-test")))
                .andExpect(status().isOk()).andReturn().getResponse();
        JsonNode operation = new JsonMapper().readTree(response.getContentAsByteArray())
                .at("/paths/~1api~1portfolio-images/get");
        var style = operation.path("parameters").valueStream()
                .filter(parameter -> parameter.path("name").asText().equals("photoStyleId"))
                .findFirst().orElseThrow();
        assertThat(style.path("in").asText()).isEqualTo("query");
        assertThat(style.path("required").asBoolean()).isFalse();
        assertThat(style.at("/schema/type").asText()).isEqualTo("integer");
        assertThat(style.at("/schema/format").asText()).isEqualTo("int64");
        assertThat(operation.path("description").asText()).contains("전문가가 등록한", "부모 중분류", "대분류", "#추천");
    }

    @Test
    void defaultPageUsesStableLatestOrderAndExcludesUnregisteredOrUnnamedMembers() throws Exception {
        mvc.perform(get("/api/portfolio-images").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.result.content[*].imageId", contains(103, 102, 101, 107)))
                .andExpect(jsonPath("$.result.content[0].expertId").value(1))
                .andExpect(jsonPath("$.result.content[0].expertNickname").value("expert1"))
                .andExpect(jsonPath("$.result.content[0].imageUrl").value("https://signed.example/portfolio/103.jpg"))
                .andExpect(jsonPath("$.result.page").value(0))
                .andExpect(jsonPath("$.result.size").value(10))
                .andExpect(jsonPath("$.result.totalElements").value(4))
                .andExpect(jsonPath("$.result.totalPages").value(1))
                .andExpect(jsonPath("$.result.last").value(true));
    }

    @Test
    void shootingFilterAndCountUseTheSameVisibilityConditions() throws Exception {
        mvc.perform(get("/api/portfolio-images?specialty=SHOOTING&size=1&page=1")
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].imageId", contains(101)))
                .andExpect(jsonPath("$.result.content[0].specialty").value("SHOOTING"))
                .andExpect(jsonPath("$.result.page").value(1))
                .andExpect(jsonPath("$.result.totalElements").value(2))
                .andExpect(jsonPath("$.result.totalPages").value(2))
                .andExpect(jsonPath("$.result.last").value(true));
    }

    @Test
    void editingFilterAndMaximumSizeAreSupported() throws Exception {
        mvc.perform(get("/api/portfolio-images?specialty=EDITING&size=100")
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].imageId", contains(102, 107)))
                .andExpect(jsonPath("$.result.totalElements").value(2));
    }

    @Test
    void firstPageReportsMorePages() throws Exception {
        mvc.perform(get("/api/portfolio-images?size=2").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content[*].imageId", contains(103, 102)))
                .andExpect(jsonPath("$.result.totalElements").value(4))
                .andExpect(jsonPath("$.result.totalPages").value(2))
                .andExpect(jsonPath("$.result.last").value(false));
    }

    @Test
    void outOfRangePageIsEmptyAndDoesNotSignUrls() throws Exception {
        mvc.perform(get("/api/portfolio-images?page=100").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content").isEmpty())
                .andExpect(jsonPath("$.result.totalElements").value(4));
        verifyNoInteractions(imageUrlProvider);
    }

    @ParameterizedTest
    @CsvSource({"2147483647,10,1", "2147483647,100,1", "2147483647,1,4",
            "2147483646,1,4", "214748365,10,1"})
    void veryLargeOutOfRangePageReturnsEmptySuccess(int page, int size, int totalPages) throws Exception {
        mvc.perform(get("/api/portfolio-images").param("page", String.valueOf(page))
                        .param("size", String.valueOf(size)).header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content").isEmpty())
                .andExpect(jsonPath("$.result.totalElements").value(4))
                .andExpect(jsonPath("$.result.page").value(page))
                .andExpect(jsonPath("$.result.size").value(size))
                .andExpect(jsonPath("$.result.totalPages").value(totalPages))
                .andExpect(jsonPath("$.result.last").value(true));
        verifyNoInteractions(imageUrlProvider);
    }

    @Test
    void veryLargePageCountRetainsSpecialtyFilter() throws Exception {
        mvc.perform(get("/api/portfolio-images?page=2147483647&specialty=SHOOTING")
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content").isEmpty())
                .andExpect(jsonPath("$.result.totalElements").value(2));
        verifyNoInteractions(imageUrlProvider);
    }

    @Test
    void noImagesReturnsEmptySuccess() throws Exception {
        jdbc.update("DELETE FROM expert_image");
        mvc.perform(get("/api/portfolio-images").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content").isEmpty())
                .andExpect(jsonPath("$.result.totalElements").value(0))
                .andExpect(jsonPath("$.result.totalPages").value(0))
                .andExpect(jsonPath("$.result.last").value(true));
        verifyNoInteractions(imageUrlProvider);
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "size=0", "size=-1", "size=101", "page=abc", "size=abc",
            "page=2147483648", "specialty=SHOOTING_EDITING", "specialty=unknown", "tag=portrait", "tag="})
    void invalidParametersReturnCommonBadRequest(String query) throws Exception {
        mvc.perform(get("/api/portfolio-images?" + query).header("Authorization", authorization))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(imageUrlProvider);
    }

    @Test
    void missingTokenReturnsCommonUnauthorized() throws Exception {
        mvc.perform(get("/api/portfolio-images"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        verifyNoInteractions(imageUrlProvider);
    }

    @Test
    void invalidTokenReturnsCommonUnauthorized() throws Exception {
        mvc.perform(get("/api/portfolio-images").header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        verifyNoInteractions(imageUrlProvider);
    }

    @Test
    void expiredTokenReturnsCommonUnauthorized() throws Exception {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().subject("1")
                .issuedAt(now.minusSeconds(600)).expiresAt(now.minusSeconds(300)).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        mvc.perform(get("/api/portfolio-images").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        verifyNoInteractions(imageUrlProvider);
    }

    @Test
    void forgedSignatureReturnsCommonUnauthorized() throws Exception {
        String token = authorization.substring("Bearer ".length());
        int signatureStart = token.lastIndexOf('.') + 1;
        char replacement = token.charAt(signatureStart) == 'A' ? 'B' : 'A';
        String forged = token.substring(0, signatureStart) + replacement + token.substring(signatureStart + 1);
        mvc.perform(get("/api/portfolio-images").header("Authorization", "Bearer " + forged))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        verifyNoInteractions(imageUrlProvider);
    }

    @Test
    void signingFailureReturnsExistingInternalError() throws Exception {
        setUpStyleMatches();
        when(imageUrlProvider.getImageUrl(anyString())).thenThrow(new IllegalStateException("signing failed"));
        mvc.perform(get("/api/portfolio-images?photoStyleId=203").header("Authorization", authorization))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
    }
}
