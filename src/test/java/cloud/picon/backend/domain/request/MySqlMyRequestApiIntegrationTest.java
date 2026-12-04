package cloud.picon.backend.domain.request;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.sql.DriverManager;
import java.sql.SQLException;

@EnabledIfEnvironmentVariable(named = "PICON_ISSUE93_MYSQL_PORT", matches = "[1-9][0-9]{0,4}")
class MySqlMyRequestApiIntegrationTest extends MyRequestApiIntegrationTest {
    @DynamicPropertySource
    static void isolatedMySql(DynamicPropertyRegistry properties) throws SQLException {
        int port = Integer.parseInt(System.getenv("PICON_ISSUE93_MYSQL_PORT"));
        String hostname = System.getenv("PICON_ISSUE93_MYSQL_HOST");
        String password = System.getenv("PICON_ISSUE93_MYSQL_PASSWORD");
        String schema = "picon_issue93_test";
        String user = "request_test";
        if (port < 1024 || port > 65535 || port == 3306 || port == 3307 || port == 33060
                || hostname == null || !hostname.matches("picon-issue93-[a-z0-9]+")) {
            throw new IllegalStateException("Expected a disposable Issue #93 MySQL container on a separate port");
        }

        String url = "jdbc:mysql://127.0.0.1:" + port + "/" + schema
                + "?sslMode=DISABLED&allowPublicKeyRetrieval=true";
        try (var connection = DriverManager.getConnection(url, user, password);
             var statement = connection.createStatement();
             var server = statement.executeQuery("SELECT @@hostname, DATABASE(), VERSION()")) {
            if (!server.next() || !hostname.equals(server.getString(1)) || !schema.equals(server.getString(2))
                    || !server.getString(3).startsWith("8.4.")) {
                throw new IllegalStateException("Expected the isolated Issue #93 MySQL 8.4 instance");
            }
        }

        properties.add("spring.datasource.url", () -> url);
        properties.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        properties.add("spring.datasource.username", () -> user);
        properties.add("spring.datasource.password", () -> password);
    }
}
