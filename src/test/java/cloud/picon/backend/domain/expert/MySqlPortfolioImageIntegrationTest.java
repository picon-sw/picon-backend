package cloud.picon.backend.domain.expert;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.sql.DriverManager;
import java.sql.SQLException;

@EnabledIfEnvironmentVariable(named = "PICON_ISSUE61_MYSQL_PORT", matches = "[1-9][0-9]{0,4}")
class MySqlPortfolioImageIntegrationTest extends PortfolioImageIntegrationTest {

    @DynamicPropertySource
    static void isolatedMySql(DynamicPropertyRegistry properties) throws SQLException {
        int port = Integer.parseInt(System.getenv("PICON_ISSUE61_MYSQL_PORT"));
        if (port < 1024 || port > 65535 || port == 3306 || port == 3307 || port == 33060) {
            throw new IllegalStateException("Expected a separate loopback port for Issue #61");
        }
        String schema = "picon_issue61_test";
        String url = "jdbc:mysql://127.0.0.1:" + port + "/" + schema
                + "?sslMode=DISABLED&allowPublicKeyRetrieval=true";
        String user = "portfolio_test";
        String password = System.getenv("PICON_ISSUE61_MYSQL_PASSWORD");
        try (var connection = DriverManager.getConnection(url, user, password);
             var statement = connection.createStatement();
             var server = statement.executeQuery("SELECT @@hostname, DATABASE(), VERSION()")) {
            if (!server.next() || !"picon-issue61-mysql".equals(server.getString(1))
                    || !schema.equals(server.getString(2)) || !server.getString(3).startsWith("8.4.")) {
                throw new IllegalStateException("Expected the disposable MySQL 8.4 instance for Issue #61");
            }
        }
        properties.add("spring.datasource.url", () -> url);
        properties.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        properties.add("spring.datasource.username", () -> user);
        properties.add("spring.datasource.password", () -> password);
    }
}
