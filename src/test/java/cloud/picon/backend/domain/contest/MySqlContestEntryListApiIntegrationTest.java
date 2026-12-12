package cloud.picon.backend.domain.contest;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.sql.DriverManager;
import java.sql.SQLException;

@EnabledIfEnvironmentVariable(named = "PICON_TEST_MYSQL_SUITE", matches = "contest-entries")
class MySqlContestEntryListApiIntegrationTest extends ContestEntryListApiIntegrationTest {

    @DynamicPropertySource
    static void isolatedMySql(DynamicPropertyRegistry properties) throws SQLException {
        String portValue = requiredEnv("PICON_TEST_MYSQL_PORT");
        String serverUuid = requiredEnv("PICON_TEST_MYSQL_SERVER_UUID");
        String password = requiredEnv("PICON_TEST_MYSQL_PASSWORD");
        if (!portValue.matches("[1-9][0-9]{3,4}")) {
            throw new IllegalStateException("PICON_TEST_MYSQL_PORT must be a valid dedicated MySQL port");
        }
        int port = Integer.parseInt(portValue);
        if (port < 1024 || port > 65535 || port == 3306 || port == 3307 || port == 33060) {
            throw new IllegalStateException("Expected a disposable local MySQL test instance");
        }
        String username = "contest_test";
        String url = "jdbc:mysql://127.0.0.1:" + port + "/picon_contest107_test"
                + "?sslMode=DISABLED&allowPublicKeyRetrieval=true";

        // Verify the disposable server and the empty schema before Hibernate is allowed to run DDL.
        try (var connection = DriverManager.getConnection(url, username, password);
             var statement = connection.createStatement()) {
            try (var server = statement.executeQuery("SELECT @@server_uuid, DATABASE(), VERSION()")) {
                if (!server.next() || !serverUuid.equals(server.getString(1))
                        || !"picon_contest107_test".equals(server.getString(2))
                        || !server.getString(3).startsWith("8.4.")) {
                    throw new IllegalStateException("Unexpected MySQL instance or test schema");
                }
            }
            try (var tables = statement.executeQuery("SHOW TABLES")) {
                if (tables.next()) {
                    throw new IllegalStateException("The disposable MySQL schema must be empty");
                }
            }
        }

        properties.add("spring.datasource.url", () -> url);
        properties.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        properties.add("spring.datasource.username", () -> username);
        properties.add("spring.datasource.password", () -> password);
    }

    private static String requiredEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " is required when PICON_TEST_MYSQL_SUITE=contest-entries");
        }
        return value;
    }
}
