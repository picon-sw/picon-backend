package cloud.picon.backend.domain.photostyle;

import cloud.picon.backend.global.apipayload.code.SuccessCode;
import cloud.picon.backend.global.jwt.JwtProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:picon-photo-style-test;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=MEMBER",
        "springdoc.api-docs.enabled=true",
        "app.swagger.username=swagger-test",
        "app.swagger.password=swagger-test"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PhotoStyleIntegrationTest {

    private static final String PATH = "/api/photo-styles";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtProvider jwtProvider;

    @Test
    void returnsAllRowsInIdOrderWithNamesAndDirectParentIds() throws Exception {
        insertStyle(400, "반려동물", null);
        insertStyle(300, "기념", 400L);
        insertStyle(500, "생일", 300L);
        insertStyle(100, "인물", null);
        insertStyle(200, "기념", 100L);
        insertStyle(50, "졸업", 200L);

        mvc.perform(get(PATH).header("Authorization", authorization()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value(SuccessCode.OK.getCode()))
                .andExpect(jsonPath("$.message").value(SuccessCode.OK.getMessage()))
                .andExpect(jsonPath("$.result[*].photoStyleId", contains(50, 100, 200, 300, 400, 500)))
                .andExpect(jsonPath("$.result[*].name", contains("졸업", "인물", "기념", "기념", "반려동물", "생일")))
                .andExpect(jsonPath("$.result[0].upperPhotoStyleId").value(200))
                .andExpect(jsonPath("$.result[1].upperPhotoStyleId").hasJsonPath())
                .andExpect(jsonPath("$.result[1].upperPhotoStyleId").value(nullValue()))
                .andExpect(jsonPath("$.result[2].upperPhotoStyleId").value(100))
                .andExpect(jsonPath("$.result[3].upperPhotoStyleId").value(400))
                .andExpect(jsonPath("$.result[4].upperPhotoStyleId").hasJsonPath())
                .andExpect(jsonPath("$.result[4].upperPhotoStyleId").value(nullValue()))
                .andExpect(jsonPath("$.result[5].upperPhotoStyleId").value(300));
    }

    @Test
    void preservesStoredParentEvenBeyondThreeLevels() throws Exception {
        insertStyle(1, "대분류", null);
        insertStyle(2, "중분류", 1L);
        insertStyle(3, "소분류", 2L);
        insertStyle(4, "추가 단계", 3L);

        mvc.perform(get(PATH).header("Authorization", authorization()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[*].photoStyleId", contains(1, 2, 3, 4)))
                .andExpect(jsonPath("$.result[3].upperPhotoStyleId").value(3));
    }

    @Test
    void emptyCatalogReturnsAnEmptyArray() throws Exception {
        mvc.perform(get(PATH).header("Authorization", authorization()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value(SuccessCode.OK.getCode()))
                .andExpect(jsonPath("$.result").isArray())
                .andExpect(jsonPath("$.result").isEmpty());
    }

    @Test
    void missingTokenReturnsUnauthorized() throws Exception {
        mvc.perform(get(PATH))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void invalidTokenReturnsUnauthorized() throws Exception {
        mvc.perform(get(PATH).header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void openApiDocumentsBearerAuthenticationAndNullableParentInResponseArray() throws Exception {
        var response = mvc.perform(get("/api/v3/api-docs").with(httpBasic("swagger-test", "swagger-test")))
                .andExpect(status().isOk()).andReturn().getResponse();
        JsonNode document = new JsonMapper().readTree(response.getContentAsByteArray());
        JsonNode operation = document.at("/paths/~1api~1photo-styles/get");
        assertThat(operation.at("/security/0/bearerAuth").isArray()).isTrue();
        assertThat(operation.path("parameters").isMissingNode()).isTrue();
        assertThat(operation.path("requestBody").isMissingNode()).isTrue();
        JsonNode responseSchema = operation.at("/responses/200/content").iterator().next().path("schema");
        JsonNode result = resolveSchema(document, responseSchema).at("/properties/result");
        assertThat(result.path("type").asText()).isEqualTo("array");
        JsonNode item = resolveSchema(document, result.path("items")).path("properties");
        assertThat(item.at("/photoStyleId/format").asText()).isEqualTo("int64");
        assertThat(item.at("/name/type").asText()).isEqualTo("string");
        JsonNode parent = item.path("upperPhotoStyleId");
        assertThat(parent.path("format").asText()).isEqualTo("int64");
        if (parent.path("type").isArray()) {
            assertThat(parent.path("type").valueStream().map(JsonNode::asText)).contains("integer", "null");
        } else {
            assertThat(parent.path("type").asText()).isEqualTo("integer");
            assertThat(parent.path("nullable").asBoolean()).isTrue();
        }
    }

    private static JsonNode resolveSchema(JsonNode document, JsonNode schema) {
        String reference = schema.path("$ref").asText("");
        return reference.startsWith("#/") ? document.at(reference.substring(1)) : schema;
    }

    private String authorization() {
        return "Bearer " + jwtProvider.createAccessToken(1L);
    }

    private void insertStyle(long id, String name, Long parentId) {
        jdbc.update("INSERT INTO photo_style(photo_style_id, name, upper_photo_style_id) VALUES (?, ?, ?)",
                id, name, parentId);
    }
}
