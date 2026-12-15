package ma.siyana;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class ActuatorExposureTest {

    private static final String SERVER = "jdbc:postgresql://127.0.0.1:54329/";
    private static final String USERNAME = "siyana";
    private static final String PASSWORD = "siyana-test";
    private static final String DATABASE = "siyana_actuator_exposure";

    @Test
    void NFROPS01_exposesOnlyHealthStatusOverHttp() throws Exception {
        // A dedicated database keeps the empty-database startup test independent of run order.
        var admin =
                new JdbcTemplate(
                        new DriverManagerDataSource(SERVER + "siyana", USERNAME, PASSWORD));
        admin.execute("drop database if exists " + DATABASE);
        admin.execute("create database " + DATABASE);

        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        String[] startupArguments = {
            "--server.address=127.0.0.1",
            "--server.port=0",
            "--spring.datasource.url=" + SERVER + DATABASE,
            "--spring.datasource.username=" + USERNAME,
            "--spring.datasource.password=" + PASSWORD,
            "--siyana.auth.signing-key=" + Base64.getEncoder().encodeToString(key)
        };

        try (var context = SpringApplication.run(SiyanaBackendApplication.class, startupArguments);
                var http = HttpClient.newHttpClient()) {
            String base =
                    "http://127.0.0.1:"
                            + context.getEnvironment().getRequiredProperty("local.server.port");

            HttpResponse<String> health = get(http, base + "/actuator/health");
            assertThat(health.statusCode()).isEqualTo(200);
            assertThat(health.body())
                    .isEqualTo("{\"groups\":[\"liveness\",\"readiness\"],\"status\":\"UP\"}");

            for (String endpoint :
                    new String[] {"env", "beans", "configprops", "heapdump", "health/db"}) {
                assertThat(get(http, base + "/actuator/" + endpoint).statusCode())
                        .as(endpoint)
                        .isEqualTo(404);
            }
        } finally {
            admin.execute("drop database if exists " + DATABASE);
        }
    }

    private static HttpResponse<String> get(HttpClient http, String url) throws Exception {
        return http.send(
                HttpRequest.newBuilder(URI.create(url)).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
