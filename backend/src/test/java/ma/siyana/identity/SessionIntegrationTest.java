package ma.siyana.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import ma.siyana.SiyanaBackendApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.yaml.snakeyaml.Yaml;

class SessionIntegrationTest {
    @Test
    void SOC01_SOC04_NFRSEC02_enforceSessionLifecycleAndLoginLimits() throws Exception {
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
                                "--spring.datasource.password=siyana-test",
                                "--siyana.auth.signing-key=" + signingKey());
                var client = HttpClient.newHttpClient()) {
            var jdbc = context.getBean(JdbcTemplate.class);
            var service = context.getBean(SessionService.class);
            verifyOpenApi(
                    context.getBean(
                            "requestMappingHandlerMapping", RequestMappingHandlerMapping.class));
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
            assertThat(JsonPath.<String>read(web.body(), "$.accountId")).isEqualTo(user.toString());
            assertThat(JsonPath.<Boolean>read(web.body(), "$.passwordChangeRequired")).isFalse();
            String cookie = refreshCookie(web);
            assertRejected(post(client, endpoint + "refresh", "mobile", "", cookie));
            assertRejected(post(client, endpoint + "refresh", "web", ""));
            var webRotated = post(client, endpoint + "refresh", "web", "", cookie);
            assertThat(webRotated.statusCode()).isEqualTo(200);
            assertThat(webRotated.body()).doesNotContain("refreshToken");
            String rotatedCookie = refreshCookie(webRotated);
            assertThat(rotatedCookie).isNotEqualTo(cookie);
            var webNext = post(client, endpoint + "refresh", "web", "", rotatedCookie);
            assertThat(webNext.statusCode()).isEqualTo(200);
            String webAccess = JsonPath.read(webNext.body(), "$.accessToken");
            assertThat(JsonPath.<String>read(webNext.body(), "$.accountId"))
                    .isEqualTo(user.toString());
            assertThat(service.authenticate(webAccess)).isEqualTo(user);
            assertRejected(post(client, endpoint + "refresh", "web", "", cookie));
            var webLogout = post(client, endpoint + "logout", "web", "", rotatedCookie);
            assertThat(webLogout.statusCode()).isEqualTo(204);
            assertThat(refreshCookie(webLogout)).isEqualTo("__Secure-siyana-refresh=");
            assertThat(webLogout.headers().firstValue("set-cookie").orElseThrow())
                    .contains("Max-Age=0");
            assertThatThrownBy(() -> service.authenticate(webAccess))
                    .isInstanceOf(SessionService.Rejected.class);
            assertRejected(post(client, endpoint + "refresh", "web", "", rotatedCookie));
            String replaced = refreshCookie(post(client, endpoint + "login", "web", credentials));
            String wrong =
                    """
                    {"email":"%s","password":"incorrect"}
                    """
                            .formatted(email);
            assertRejected(post(client, endpoint + "login", "web", wrong, replaced));
            assertThat(post(client, endpoint + "refresh", "web", "", replaced).statusCode())
                    .isEqualTo(200);
            var replacing = post(client, endpoint + "login", "web", credentials, replaced);
            assertThat(replacing.statusCode()).isEqualTo(200);
            assertRejected(post(client, endpoint + "refresh", "web", "", replaced));
            assertThat(
                            post(client, endpoint + "refresh", "web", "", refreshCookie(replacing))
                                    .statusCode())
                    .isEqualTo(200);
            jdbc.update("UPDATE siyana.login_attempts SET expires_at = now()");
            assertProblem(
                    post(client, endpoint + "login", "", credentials), 400, "INVALID_REQUEST");
            verifyInvalidLoginRequests(client, endpoint + "login");
            verifyStructuredErrors(client, endpoint + "login", jdbc, credentials);

            var login = post(client, endpoint + "login", "mobile", credentials);
            assertThat(login.statusCode()).isEqualTo(200);
            String access = JsonPath.read(login.body(), "$.accessToken");
            String refresh = JsonPath.read(login.body(), "$.refreshToken");
            assertThat(JsonPath.<String>read(login.body(), "$.accountId"))
                    .isEqualTo(user.toString());
            assertThat(JsonPath.<Boolean>read(login.body(), "$.passwordChangeRequired")).isFalse();
            assertThat(service.authenticate(access)).isEqualTo(user);
            var lost = post(client, endpoint + "refresh", "mobile", tokenBody(refresh));
            assertThat(lost.statusCode()).isEqualTo(200);
            String lostRefresh = JsonPath.read(lost.body(), "$.refreshToken");
            var rotated = post(client, endpoint + "refresh", "mobile", tokenBody(refresh));
            assertThat(rotated.statusCode()).isEqualTo(200);
            String rotatedAccess = JsonPath.read(rotated.body(), "$.accessToken");
            String rotatedRefresh = JsonPath.read(rotated.body(), "$.refreshToken");
            assertThat(rotatedRefresh).isNotEqualTo(lostRefresh);
            assertThatThrownBy(() -> service.authenticate(access))
                    .isInstanceOf(SessionService.Rejected.class);
            assertThat(service.authenticate(rotatedAccess)).isEqualTo(user);
            var next = post(client, endpoint + "refresh", "mobile", tokenBody(rotatedRefresh));
            assertThat(next.statusCode()).isEqualTo(200);
            String nextAccess = JsonPath.read(next.body(), "$.accessToken");
            String nextRefresh = JsonPath.read(next.body(), "$.refreshToken");
            assertThat(JsonPath.<String>read(next.body(), "$.accountId"))
                    .isEqualTo(user.toString());
            for (String retired : List.of(refresh, lostRefresh)) {
                assertRejected(post(client, endpoint + "refresh", "mobile", tokenBody(retired)));
            }
            for (String missing : List.of("", "{}")) {
                assertProblem(
                        post(client, endpoint + "logout", "mobile", missing),
                        400,
                        "INVALID_REQUEST");
            }
            assertThat(service.authenticate(nextAccess)).isEqualTo(user);
            assertThat(
                            post(client, endpoint + "logout", "mobile", tokenBody(nextRefresh))
                                    .statusCode())
                    .isEqualTo(204);
            assertThatThrownBy(() -> service.authenticate(nextAccess))
                    .isInstanceOf(SessionService.Rejected.class);
            assertRejected(post(client, endpoint + "refresh", "mobile", tokenBody(nextRefresh)));

            var tx = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
            logoutDuringRefresh(
                    service,
                    jdbc,
                    tx,
                    service.login(email, password, "mobile", "198.51.100.6", null).refreshToken());
            concurrentWebRefresh(client, endpoint + "refresh", service, jdbc, tx, email, password);
            loginDuringAccountUpdate(service, jdbc, tx, user, email, password);
            boundReplayWindow(service, jdbc, user, email, password);
            rejectExpiredSession(client, endpoint, service, jdbc, email, password);
            verifyLoginLimits(client, endpoint, jdbc, service, email, password, credentials);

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
            assertRejected(post(client, endpoint + "login", "mobile", credentials));
        } finally {
            admin.execute("DROP DATABASE " + database);
        }
    }

    private static void verifyInvalidLoginRequests(HttpClient client, String login)
            throws Exception {
        for (String body :
                List.of(
                        "{",
                        "{}",
                        "{\"email\":\"test@example.invalid\"}",
                        "{\"email\":\"invalid\",\"password\":\"fictional-password\"}",
                        "{\"email\":\"test@example.invalid\",\"password\":42}",
                        "{\"email\":\"test@example.invalid\",\"password\":\" \"}",
                        "{\"email\":\"test@example.invalid\",\"password\":\"%s\"}"
                                .formatted("é".repeat(37)))) {
            var response = post(client, login, "web", body);
            assertProblem(response, 400, "INVALID_REQUEST");
            assertThat(response.body())
                    .doesNotContain("test@example.invalid", "fictional-password");
        }
    }

    private static void logoutDuringRefresh(
            SessionService service, JdbcTemplate jdbc, TransactionTemplate tx, String original)
            throws Exception {
        var refreshUpdated = new CountDownLatch(1);
        var logoutPid = new CompletableFuture<Integer>();
        try (var executor = Executors.newSingleThreadExecutor()) {
            var logout =
                    executor.submit(() -> {
                        if (!refreshUpdated.await(5, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("Refresh did not acquire the session");
                        }
                        tx.executeWithoutResult(status -> {
                            logoutPid.complete(
                                    jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class));
                            service.logout(original, "mobile");
                        });
                        return null;
                    });
            var rotated =
                    tx.execute(status -> {
                        var tokens = service.refresh(original, "mobile");
                        refreshUpdated.countDown();
                        awaitBlocked(jdbc, logoutPid);
                        return tokens;
                    });
            logout.get(5, TimeUnit.SECONDS);
            assertThatThrownBy(() -> service.authenticate(rotated.accessToken()))
                    .isInstanceOf(SessionService.Rejected.class);
            assertThatThrownBy(() -> service.refresh(rotated.refreshToken(), "mobile"))
                    .isInstanceOf(SessionService.Rejected.class);
        }
    }

    private static void concurrentWebRefresh(
            HttpClient client,
            String refresh,
            SessionService service,
            JdbcTemplate jdbc,
            TransactionTemplate tx,
            String email,
            String password)
            throws Exception {
        for (int lastArrival = 0; lastArrival < 2; lastArrival++) {
            var login = service.login(email, password, "web", "198.51.100.6", null);
            UUID user = service.authenticate(login.accessToken());
            var responses = concurrentRefresh(service, jdbc, tx, login.refreshToken());
            var kept = responses.get(lastArrival);
            var other = responses.get(1 - lastArrival);
            assertThat(service.authenticate(kept.accessToken())).isEqualTo(user);
            assertThat(service.authenticate(other.accessToken())).isEqualTo(user);
            var renewed = post(client, refresh, "web", "", webCookie(kept.refreshToken()));
            assertThat(renewed.statusCode()).isEqualTo(200);
            String renewedAccess = JsonPath.read(renewed.body(), "$.accessToken");
            assertThat(service.authenticate(renewedAccess)).isEqualTo(user);
            assertThat(refreshCookie(renewed)).isNotEqualTo(webCookie(kept.refreshToken()));
            for (String retired : List.of(login.refreshToken(), other.refreshToken())) {
                assertRejected(post(client, refresh, "web", "", webCookie(retired)));
            }
            assertThatThrownBy(() -> service.authenticate(other.accessToken()))
                    .isInstanceOf(SessionService.Rejected.class);
        }
    }

    private static void loginDuringAccountUpdate(
            SessionService service,
            JdbcTemplate jdbc,
            TransactionTemplate tx,
            UUID user,
            String email,
            String password) {
        try (var executor = Executors.newSingleThreadExecutor()) {
            tx.executeWithoutResult(status -> {
                jdbc.update("UPDATE siyana.users SET enabled = true WHERE id = ?", user);
                var login =
                        executor.submit(() ->
                                service.login(email, password, "mobile", "198.51.100.9", null));
                assertThat(login).succeedsWithin(Duration.ofSeconds(5));
            });
        }
    }

    private static void boundReplayWindow(
            SessionService service, JdbcTemplate jdbc, UUID user, String email, String password) {
        String original =
                service.login(email, password, "mobile", "198.51.100.6", null).refreshToken();
        var first = service.refresh(original, "mobile");
        var retried = service.refresh(original, "mobile");
        ageRenewal(jdbc, original, "2 minutes");
        assertThatThrownBy(() -> service.refresh(original, "mobile"))
                .isInstanceOf(SessionService.Rejected.class);
        assertThat(service.authenticate(first.accessToken())).isEqualTo(user);
        assertThat(service.authenticate(retried.accessToken())).isEqualTo(user);
        assertThat(service.refresh(first.refreshToken(), "mobile")).isNotNull();

        String replayed =
                service.login(email, password, "mobile", "198.51.100.6", null).refreshToken();
        service.refresh(replayed, "mobile");
        ageRenewal(jdbc, replayed, "1 minute");
        service.refresh(replayed, "mobile");
        ageRenewal(jdbc, replayed, "1 minute");
        assertThatThrownBy(() -> service.refresh(replayed, "mobile"))
                .isInstanceOf(SessionService.Rejected.class);
    }

    private static void rejectExpiredSession(
            HttpClient client,
            String endpoint,
            SessionService service,
            JdbcTemplate jdbc,
            String email,
            String password)
            throws Exception {
        var tokens = service.login(email, password, "mobile", "198.51.100.6", null);
        assertThat(
                        jdbc.update(
                                """
                                UPDATE siyana.refresh_sessions SET refresh_until = now()
                                WHERE id = (
                                    SELECT session_id FROM siyana.session_refresh_tokens
                                    WHERE token_hash = encode(sha256(convert_to(?, 'UTF8')), 'hex')
                                )
                                """,
                                tokens.refreshToken()))
                .isEqualTo(1);
        assertThatThrownBy(() -> service.authenticate(tokens.accessToken()))
                .isInstanceOf(SessionService.Rejected.class);
        String body = tokenBody(tokens.refreshToken());
        assertRejected(post(client, endpoint + "refresh", "mobile", body));
        for (int attempt = 0; attempt < 2; attempt++) {
            assertThat(post(client, endpoint + "logout", "mobile", body).statusCode())
                    .isEqualTo(204);
        }
    }

    private static void ageRenewal(JdbcTemplate jdbc, String token, String age) {
        jdbc.update(
                """
                UPDATE siyana.refresh_sessions SET renewed_at = renewed_at - ?::interval
                WHERE id = (
                    SELECT session_id FROM siyana.session_refresh_tokens
                    WHERE token_hash = encode(sha256(convert_to(?, 'UTF8')), 'hex')
                )
                """,
                age,
                token);
    }

    private static List<SessionService.Tokens> concurrentRefresh(
            SessionService service, JdbcTemplate jdbc, TransactionTemplate tx, String original)
            throws Exception {
        var firstUpdated = new CountDownLatch(1);
        var secondPid = new CompletableFuture<Integer>();
        try (var executor = Executors.newSingleThreadExecutor()) {
            var second =
                    executor.submit(() -> {
                        if (!firstUpdated.await(5, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("Refresh did not acquire the session");
                        }
                        return tx.execute(status -> {
                            secondPid.complete(
                                    jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class));
                            return service.refresh(original, "web");
                        });
                    });
            var first =
                    tx.execute(status -> {
                        var tokens = service.refresh(original, "web");
                        firstUpdated.countDown();
                        awaitBlocked(jdbc, secondPid);
                        return tokens;
                    });
            return List.of(first, second.get(5, TimeUnit.SECONDS));
        }
    }

    private static void awaitBlocked(JdbcTemplate jdbc, CompletableFuture<Integer> pid) {
        await().pollInSameThread()
                .atMost(Duration.ofSeconds(5))
                .until(() ->
                        pid.isDone()
                                && Boolean.TRUE.equals(
                                        jdbc.queryForObject(
                                                "SELECT pg_backend_pid() = ANY(pg_blocking_pids(?))",
                                                Boolean.class,
                                                pid.join())));
    }

    private static void verifyLoginLimits(
            HttpClient client,
            String endpoint,
            JdbcTemplate jdbc,
            SessionService service,
            String email,
            String password,
            String credentials)
            throws Exception {
        String login = endpoint + "login";
        String invalid =
                """
                {"email":" TEST@example.invalid ","password":"incorrect"}
                """;
        for (int i = 0; i < 5; i++) {
            assertRejected(post(client, login, "mobile", invalid));
        }
        assertThrottled(post(client, login, "web", credentials));
        assertThat(service.login(email, password, "mobile", "198.51.100.7", null)).isNotNull();
        jdbc.update("UPDATE siyana.login_attempts SET expires_at = now()");
        assertThat(post(client, login, "web", credentials).statusCode()).isEqualTo(200);

        String crowded = "198.51.100.8";
        for (int i = 0; i < 20; i++) {
            String unknown = "unknown" + i + "@example.invalid";
            assertThatThrownBy(() -> service.login(unknown, "incorrect", "mobile", crowded, null))
                    .isInstanceOf(SessionService.Rejected.class);
        }
        assertThatThrownBy(() -> service.login(email, password, "mobile", crowded, null))
                .isInstanceOf(LoginAttemptLimits.Throttled.class);
        assertThat(post(client, login, "mobile", credentials).statusCode()).isEqualTo(200);
        jdbc.update("UPDATE siyana.login_attempts SET expires_at = now()");
    }

    private static void verifyStructuredErrors(
            HttpClient client, String login, JdbcTemplate jdbc, String credentials)
            throws Exception {
        var unsupported =
                client.send(
                        HttpRequest.newBuilder(URI.create(login))
                                .header("Content-Type", "text/plain")
                                .header("X-Siyana-Client", "web")
                                .POST(HttpRequest.BodyPublishers.ofString(credentials))
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
        assertProblem(unsupported, 415, "INVALID_REQUEST");
        var wrongMethod =
                client.send(
                        HttpRequest.newBuilder(URI.create(login)).GET().build(),
                        HttpResponse.BodyHandlers.ofString());
        assertProblem(wrongMethod, 405, "INVALID_REQUEST");
        assertThat(wrongMethod.headers().firstValue("allow")).contains("POST");

        jdbc.execute("ALTER TABLE siyana.users RENAME TO users_unavailable");
        try {
            var failure = post(client, login, "mobile", credentials);
            assertProblem(failure, 500, "INTERNAL_ERROR");
            assertThat(failure.body()).doesNotContain("users", "SQL", "trace", "Exception");
        } finally {
            jdbc.execute("ALTER TABLE siyana.users_unavailable RENAME TO users");
        }
    }

    private static String signingKey() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }

    private static void assertThrottled(HttpResponse<String> response) {
        assertProblem(response, 429, "LOGIN_THROTTLED");
        assertThat(response.headers().firstValue("retry-after")).contains("60");
    }

    private static void verifyOpenApi(RequestMappingHandlerMapping mappings) throws Exception {
        var routes =
                mappings.getHandlerMethods().entrySet().stream()
                        .filter(entry -> entry.getValue().getBeanType() == SessionController.class)
                        .flatMap(entry -> {
                            assertThat(entry.getKey().getMethodsCondition().getMethods())
                                    .containsExactly(RequestMethod.POST);
                            return entry.getKey().getPatternValues().stream();
                        })
                        .collect(Collectors.toSet());
        try (var reader = Files.newBufferedReader(Path.of("..", "docs", "openapi", "auth.yml"))) {
            Map<?, ?> contract = new Yaml().load(reader);
            assertThat(contract.get("openapi")).isEqualTo("3.0.3");
            Map<?, ?> paths = (Map<?, ?>) contract.get("paths");
            assertThat(paths.keySet()).isEqualTo(routes);
            for (Object operations : paths.values()) {
                assertThat(((Map<?, ?>) operations).keySet()).isEqualTo(Set.of("post"));
            }
        }
    }

    private static String refreshCookie(HttpResponse<String> response) {
        String header = response.headers().firstValue("set-cookie").orElseThrow();
        assertThat(header)
                .startsWith("__Secure-siyana-refresh=")
                .contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1/auth");
        return header.split(";", 2)[0];
    }

    private static void assertRejected(HttpResponse<String> response) {
        assertProblem(response, 401, "SESSION_REJECTED");
    }

    private static void assertProblem(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(response.headers().firstValue("content-type").orElseThrow())
                .startsWith("application/problem+json");
        assertThat(JsonPath.<String>read(response.body(), "$.code")).isEqualTo(code);
    }

    private static String webCookie(String token) {
        return "__Secure-siyana-refresh=" + token;
    }

    private static String tokenBody(String token) {
        return """
        {"refreshToken":"%s"}
        """
                .formatted(token);
    }

    private static HttpResponse<String> post(
            HttpClient client, String url, String kind, String json) throws Exception {
        return post(client, url, kind, json, null);
    }

    private static HttpResponse<String> post(
            HttpClient client, String url, String kind, String json, String cookie)
            throws Exception {
        var request =
                HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/json");
        if (!kind.isEmpty()) {
            request.header("X-Siyana-Client", kind);
        }
        if (cookie != null) {
            request.header("Cookie", cookie);
        }
        return client.send(
                request.POST(HttpRequest.BodyPublishers.ofString(json)).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
