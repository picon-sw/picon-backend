package cloud.picon.backend.domain.expert;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:expert-image-index-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=MEMBER",
        "spring.jpa.hibernate.ddl-auto=update"
})
@ActiveProfiles("test")
class ExpertImageIndexSchemaTest {

    @Autowired JdbcTemplate jdbc;

    @Test
    void hibernateCreatesFeedIndexInQueryOrder() {
        assertThat(jdbc.queryForList("""
                SELECT LOWER(COLUMN_NAME)
                FROM INFORMATION_SCHEMA.INDEX_COLUMNS
                WHERE UPPER(TABLE_SCHEMA) = 'PUBLIC'
                  AND LOWER(TABLE_NAME) = 'expert_image'
                  AND LOWER(INDEX_NAME) = 'idx_expert_image_specialty_created'
                ORDER BY ORDINAL_POSITION
                """, String.class))
                .containsExactly("specialty", "created_at", "expert_image_id");
    }
}
