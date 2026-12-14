package ma.siyana.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import ma.siyana.SiyanaBackendApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class SessionIntegrationTest {
    @Test
    void SOC01_loginRotateLogoutAndDenyDisabledAccount() throws Exception {
        String baseUrl = "jdbc:postgresql://127.0.0.1:54329/";
        String database = "session_test_" + UUID.randomUUID().toString().replace("-", "");
        var admin =
                new JdbcTemplate(
                        new DriverManagerDataSource(baseUrl + "postgres", "siyana", "siyana-test"));
        admin.execute("CREATE DATABASE " + database);
        try (var context =
                        SpringApplication.run(
                                SiyanaBackendApplication.class,
                                "--server.address=127.0.0.1",
                                "--server.port=0",
                                "--spring.datasource.url=" + baseUrl + database,
                                "--spring.datasource.username=siyana",
                                "--spring.datasource.password=siyana-test");
                var client = HttpClient.newHttpClient()) {
            var jdbc = context.getBean(JdbcTemplate.class);
            var service = context.getBean(SessionService.class);
            UUID user = UUID.randomUUID();
            String email = "test@example.invalid";
            String password = UUID.randomUUID().toString();
            jdbc.update(
                    "INSERT INTO siyana.users (id, email, password_hash) VALUES (?, ?, ?)",
                    user,
                    email,
                    new BCryptPasswordEncoder().encode(password));
            String endpoint =
                    "http://127.0.0.1:"
                            + ((WebServerApplicationContext) context).getWebServer().getPort()
                            + "/api/v1/auth/";
            String credentials =
                    """
                    {"email":"%s","password":"%s"}
                    """
                            .formatted(email, password);
            var web = post(client, endpoint + "login", "web", credentials);
            assertThat(web.statusCode()).isEqualTo(200);
            assertThat(web.body()).doesNotContain("refreshToken");
            assertThat(web.headers().firstValue("set-cookie").orElseThrow())
                    .contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1/auth");
            assertThat(post(client, endpoint + "login", "", credentials).statusCode())
                    .isEqualTo(400);

            var login = post(client, endpoint + "login", "mobile", credentials);
            assertThat(login.statusCode()).isEqualTo(200);
            String access = JsonPath.read(login.body(), "$.accessToken");
            String refresh = JsonPath.read(login.body(), "$.refreshToken");
            assertThat(service.authenticate(access)).isEqualTo(user);
            var rotated = post(client, endpoint + "refresh", "mobile", tokenBody(refresh));
            assertThat(rotated.statusCode()).isEqualTo(200);
            String rotatedAccess = JsonPath.read(rotated.body(), "$.accessToken");
            String rotatedRefresh = JsonPath.read(rotated.body(), "$.refreshToken");
            assertThat(
                            post(client, endpoint + "refresh", "mobile", tokenBody(refresh))
                                    .statusCode())
                    .isEqualTo(401);
            assertThatThrownBy(() -> service.authenticate(access))
                    .isInstanceOf(SessionService.Rejected.class);
            assertThat(service.authenticate(rotatedAccess)).isEqualTo(user);
            assertThat(
                            post(client, endpoint + "logout", "mobile", tokenBody(rotatedRefresh))
                                    .statusCode())
                    .isEqualTo(204);
            assertThatThrownBy(() -> service.authenticate(rotatedAccess))
                    .isInstanceOf(SessionService.Rejected.class);
            assertThat(
                            post(client, endpoint + "refresh", "mobile", tokenBody(rotatedRefresh))
                                    .statusCode())
                    .isEqualTo(401);

            var active = post(client, endpoint + "login", "mobile", credentials);
            String activeAccess = JsonPath.read(active.body(), "$.accessToken");
            String activeRefresh = JsonPath.read(active.body(), "$.refreshToken");
            jdbc.update("UPDATE siyana.users SET enabled = false WHERE id = ?", user);
            assertThatThrownBy(() -> service.authenticate(activeAccess))
                    .isInstanceOf(SessionService.Rejected.class);
            assertThat(
                            post(client, endpoint + "refresh", "mobile", tokenBody(activeRefresh))
                                    .statusCode())
                    .isEqualTo(401);
            assertThat(post(client, endpoint + "login", "mobile", credentials).statusCode())
                    .isEqualTo(401);
        } finally {
            admin.execute("DROP DATABASE " + database);
        }
    }

    private static String tokenBody(String token) {
        return """
        {"refreshToken":"%s"}
        """
                .formatted(token);
    }

    private static HttpResponse<String> post(
            HttpClient client, String url, String kind, String json) throws Exception {
        var request =
                HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/json");
        if (!kind.isEmpty()) {
            request.header("X-Siyana-Client", kind);
        }
        return client.send(
                request.POST(HttpRequest.BodyPublishers.ofString(json)).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
