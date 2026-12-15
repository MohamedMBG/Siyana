package ma.siyana.sync;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import ma.siyana.SiyanaBackendApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class SyncIntegrationTest {
    @Test
    void SYN02_duplicateCommandHasOneEffectAndJournalEnforcesScope() throws Exception {
        String dbName = "sync_test_" + UUID.randomUUID().toString().replace("-", "");
        String base = "jdbc:postgresql://127.0.0.1:54329/";
        var admin =
                new JdbcTemplate(
                        new DriverManagerDataSource(base + "postgres", "siyana", "siyana-test"));
        admin.execute("create database " + dbName);

        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        try (var context =
                        SpringApplication.run(
                                SiyanaBackendApplication.class,
                                "--server.address=127.0.0.1",
                                "--server.port=0",
                                "--spring.datasource.url=" + base + dbName,
                                "--spring.datasource.username=siyana",
                                "--spring.datasource.password=siyana-test",
                                "--siyana.auth.signing-key="
                                        + Base64.getEncoder().encodeToString(key));
                var http = HttpClient.newHttpClient()) {
            String url =
                    "http://127.0.0.1:"
                            + ((WebServerApplicationContext) context).getWebServer().getPort()
                            + "/api/v1";
            var jdbc = context.getBean(JdbcTemplate.class);

            UUID order = UUID.randomUUID();
            UUID owner = UUID.randomUUID();
            UUID other = UUID.randomUUID();
            UUID device = UUID.randomUUID();
            UUID operation = UUID.randomUUID();
            String password = UUID.randomUUID().toString();
            String hash = new BCryptPasswordEncoder().encode(password);
            jdbc.update(
                    "insert into siyana.users (id, email, password_hash) values (?, ?, ?), (?, ?, ?)",
                    owner,
                    "owner@example.invalid",
                    hash,
                    other,
                    "other@example.invalid",
                    hash);
            jdbc.update(
                    "insert into siyana.sync_work_order (id, account_id, equipment_id, equipment_name) values (?, ?, ?, ?)",
                    order,
                    owner,
                    UUID.randomUUID(),
                    "Fictional pump");
            String token = login(http, url, "owner@example.invalid", password);
            String otherToken = login(http, url, "other@example.invalid", password);
            for (String path : List.of("/equipment", "/sync/bootstrap", "/sync/changes")) {
                var denied = get(http, url + path, "invalid");
                assertThat(denied.statusCode()).isEqualTo(401);
                assertThat((String) JsonPath.read(denied.body(), "$.code"))
                        .isEqualTo("SESSION_REJECTED");
            }
            assertThat(
                            (List<?>)
                                    JsonPath.read(
                                            get(http, url + "/equipment", otherToken).body(), "$"))
                    .isEmpty();
            var snapshot = get(http, url + "/sync/bootstrap", otherToken);
            assertThat((List<?>) JsonPath.read(snapshot.body(), "$.workOrders")).isEmpty();
            String json =
                    """
                    {"deviceId":"%s","operationId":"%s","workOrderId":"%s","baseVersion":0,"narrative":"Fictional visit"}
                    """
                            .formatted(device, operation, order);
            var first = post(http, url + "/sync/operations", token, json);
            var second = post(http, url + "/sync/operations", token, json);
            assertThat(first.statusCode()).isEqualTo(200);
            assertThat(second.statusCode()).isEqualTo(200);
            assertThat(second.body()).isEqualTo(first.body());
            assertThat(jdbc.queryForObject("select count(*) from siyana.sync_report", Long.class))
                    .isEqualTo(1L);
            assertThat(
                            post(
                                            http,
                                            url + "/sync/operations",
                                            token,
                                            json.replace("Fictional visit", "Different text"))
                                    .statusCode())
                    .isEqualTo(409);
            var deniedOrder = post(http, url + "/sync/operations", otherToken, json);
            assertThat(deniedOrder.statusCode()).isEqualTo(404);
            assertThat((String) JsonPath.read(deniedOrder.body(), "$.code"))
                    .isEqualTo("WORK_ORDER_NOT_FOUND");
            var stale =
                    post(
                            http,
                            url + "/sync/operations",
                            token,
                            json.replace(operation.toString(), UUID.randomUUID().toString()));
            assertThat(stale.statusCode()).isEqualTo(409);
            assertThat((String) JsonPath.read(stale.body(), "$.code"))
                    .isEqualTo("VERSION_CONFLICT");
            assertThat((Integer) JsonPath.read(stale.body(), "$.currentVersion")).isEqualTo(1);
            var invalid = get(http, url + "/sync/changes?cursor=2", token);
            assertThat(invalid.statusCode()).isEqualTo(400);
            assertThat((String) JsonPath.read(invalid.body(), "$.code"))
                    .isEqualTo("INVALID_CURSOR_OR_LIMIT");
            String next =
                    json.replace(operation.toString(), UUID.randomUUID().toString())
                            .replace("\"baseVersion\":0", "\"baseVersion\":1");
            assertThat(post(http, url + "/sync/operations", token, next).statusCode())
                    .isEqualTo(200);
            String page = get(http, url + "/sync/changes?limit=1", token).body();
            assertThat((Boolean) JsonPath.read(page, "$.hasMore")).isTrue();
            assertThat((Integer) JsonPath.read(page, "$.nextCursor")).isEqualTo(1);
            String last = get(http, url + "/sync/changes?cursor=1&limit=1", token).body();
            assertThat((Boolean) JsonPath.read(last, "$.hasMore")).isFalse();
            assertThat((Integer) JsonPath.read(last, "$.nextCursor")).isEqualTo(2);
            var bootstrap = get(http, url + "/sync/bootstrap", token);
            assertThat(bootstrap.statusCode()).isEqualTo(200);
            assertThat((Integer) JsonPath.read(bootstrap.body(), "$.nextCursor")).isEqualTo(2);
            assertThat((List<?>) JsonPath.read(bootstrap.body(), "$.changes")).hasSize(2);
            var differentDevice = json.replace(device.toString(), UUID.randomUUID().toString());
            assertThat(post(http, url + "/sync/operations", token, differentDevice).statusCode())
                    .isEqualTo(409);
            String hidden = get(http, url + "/sync/changes", otherToken).body();
            assertThat((List<?>) JsonPath.read(hidden, "$.changes")).isEmpty();
            jdbc.update("update siyana.users set enabled = false where id = ?", owner);
            assertThat(post(http, url + "/sync/operations", token, json).statusCode())
                    .isEqualTo(401);
        } finally {
            admin.execute("drop database " + dbName);
        }
    }

    private static String login(HttpClient http, String url, String email, String password)
            throws Exception {
        var request =
                HttpRequest.newBuilder(URI.create(url + "/auth/login"))
                        .header("X-Siyana-Client", "mobile")
                        .header("Content-Type", "application/json")
                        .POST(
                                HttpRequest.BodyPublishers.ofString(
                                        """
                                        {"email":"%s","password":"%s"}
                                        """
                                                .formatted(email, password)))
                        .build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        return JsonPath.read(response.body(), "$.accessToken");
    }

    private static HttpResponse<String> post(HttpClient http, String url, String token, String json)
            throws Exception {
        return http.send(
                HttpRequest.newBuilder(URI.create(url))
                        .header("Authorization", "Bearer " + token)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> get(HttpClient http, String url, String token)
            throws Exception {
        return http.send(
                HttpRequest.newBuilder(URI.create(url))
                        .header("Authorization", "Bearer " + token)
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
