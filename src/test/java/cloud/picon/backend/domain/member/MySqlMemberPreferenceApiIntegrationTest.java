package cloud.picon.backend.domain.member;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@EnabledIfEnvironmentVariable(named = "PICON_TEST_MYSQL_SUITE", matches = "preferences")
class MySqlMemberPreferenceApiIntegrationTest extends MemberPreferenceApiIntegrationTest {
    @DynamicPropertySource
    static void isolatedMySql(DynamicPropertyRegistry properties) throws java.sql.SQLException {
        // 기존 mypage와 같은 격리 검증을 사용하되 빈 스키마에서 별도 실행한다.
        MySqlMyPageApiIntegrationTest.isolatedMySql(properties);
    }
}
