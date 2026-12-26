package in.lekhai.cucumber;

import io.cucumber.spring.CucumberContextConfiguration;
import io.restassured.RestAssured;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.images.builder.Transferable;

/**
 * Cucumber scenarios wipe users/shops via /api/test/cleanup/all before each scenario,
 * so they must never run against the local dev database. They get a throwaway
 * Postgres container instead (database "lekhai_test").
 *
 * The container is bootstrapped with the same sql/init.sql used for the real
 * Postgres, so the app connects as the non-superuser lekhai_user (as in dev/prod)
 * rather than Testcontainers' default superuser, which would bypass RLS.
 */
@CucumberContextConfiguration
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public class CucumberSpringConfiguration {

    private static final String TEST_DB = "lekhai_test";
    private static final String APP_USER = "lekhai_user";
    private static final String APP_PASSWORD = "password";

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName(TEST_DB)
            .withUsername("postgres")
            .withPassword("postgres")
            .withCopyToContainer(Transferable.of(initScript()), "/docker-entrypoint-initdb.d/01-init.sql");

    static {
        POSTGRES.start();
    }

    /** sql/init.sql hardcodes database "lekhai"; retarget it to the test database. */
    private static String initScript() {
        try {
            String sql = Files.readString(Path.of("sql/init.sql"));
            return sql.replaceAll("\\blekhai\\b", TEST_DB);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read sql/init.sql", e);
        }
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", () -> APP_USER);
        registry.add("spring.datasource.password", () -> APP_PASSWORD);
    }

    @LocalServerPort
    private int port;

    @PostConstruct
    public void setupRestAssured() {
        RestAssured.baseURI = "http://localhost";
        RestAssured.port = port;
        RestAssured.enableLoggingOfRequestAndResponseIfValidationFails();
    }
}
