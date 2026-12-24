package ma.siyana.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import ma.siyana.SiyanaBackendApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;

@ExtendWith(OutputCaptureExtension.class)
class TemporaryPasswordIntegrationTest {
    private static final String BASE = "jdbc:postgresql://127.0.0.1:54329/";
    private static final BCryptPasswordEncoder BCRYPT = new BCryptPasswordEncoder();
    private static final JdbcTemplate SERVER =
            new JdbcTemplate(
                    new DriverManagerDataSource(BASE + "postgres", "siyana", "siyana-test"));

    @Test
    void SOC07_bootstrapCreatesOneTemporaryAdministratorOnlyOnAnEmptyDatabase(CapturedOutput output)
            throws Exception {
        String database = createDatabase();
        String password = secret();
        String shortPassword = secret().substring(0, 11);
        List<String> secrets = new ArrayList<>(List.of(password, shortPassword));
        try {
            for (String[] invalid :
                    List.of(
                            bootstrap("admin@example.invalid", shortPassword),
                            bootstrap("not-an-email", password),
                            bootstrap("admin@example.invalid", ""),
                            bootstrap("", password))) {
                assertThatThrownBy(() -> start(database, invalid).close())
                        .satisfies(failure -> {
                            for (Throwable cause = failure;
                                    cause != null;
                                    cause = cause.getCause()) {
                                assertThat(String.valueOf(cause.getMessage()))
                                        .doesNotContain(password, shortPassword);
                            }
                        });
            }
            try (var context = start(database)) {
                assertThat(
                                jdbc(context)
                                        .queryForObject(
                                                "SELECT count(*) FROM siyana.users", Integer.class))
                        .isZero();
            }

            UUID admin;
            try (var context = start(database, bootstrap(" Admin@Example.invalid ", password));
                    var http = HttpClient.newHttpClient()) {
                var jdbc = jdbc(context);
                var row =
                        jdbc.queryForMap(
                                "SELECT id, email, password_hash, enabled, must_change_password FROM siyana.users");
                admin = (UUID) row.get("id");
                assertThat(row.get("email")).isEqualTo("admin@example.invalid");
                assertThat(row.get("enabled")).isEqualTo(true);
                assertThat(row.get("must_change_password")).isEqualTo(true);
                assertThat(BCRYPT.matches(password, (String) row.get("password_hash"))).isTrue();
                assertThat(roles(jdbc, admin)).containsExactly("ADMIN");
                var login = login(http, api(context), "mobile", "admin@example.invalid", password);
                assertThat(login.statusCode()).isEqualTo(200);
                assertThat(JsonPath.<Boolean>read(login.body(), "$.passwordChangeRequired"))
                        .isTrue();
            }

            // Once an account exists, the variables are ignored, even invalid ones.
            String other = secret();
            secrets.add(other);
            for (String[] ignored :
                    List.of(
                            bootstrap("other@example.invalid", other),
                            bootstrap("not-an-email", shortPassword))) {
                try (var context = start(database, ignored)) {
                    var jdbc = jdbc(context);
                    assertThat(jdbc.queryForList("SELECT id FROM siyana.users", UUID.class))
                            .containsExactly(admin);
                    assertThat(
                                    BCRYPT.matches(
                                            password,
                                            jdbc.queryForObject(
                                                    "SELECT password_hash FROM siyana.users",
                                                    String.class)))
                            .isTrue();
                }
            }
        } finally {
            dropDatabase(database);
        }

        // Two instances starting together on an empty database create a single administrator.
        String concurrent = createDatabase();
        try (var context = start(concurrent)) {
            var dataSource = context.getBean(DataSource.class);
            var bootstraps =
                    List.of("first", "second").stream()
                            .map(name ->
                                    new AdministratorBootstrap(
                                            name + "@example.invalid",
                                            password,
                                            dataSource,
                                            context.getBean(PlatformTransactionManager.class),
                                            context.getBean(Passwords.class)))
                            .toList();
            var jdbc = jdbc(context);
            try (var pool = Executors.newFixedThreadPool(2);
                    var connection = dataSource.getConnection()) {
                try (var lock = connection.prepareStatement("SELECT pg_advisory_lock(?)::text")) {
                    lock.setLong(1, AdministratorBootstrap.LOCK);
                    lock.executeQuery().close();
                }
                var runs =
                        bootstraps.stream()
                                .map(bootstrap ->
                                        CompletableFuture.runAsync(() -> bootstrap.run(null), pool))
                                .toList();
                await().atMost(Duration.ofSeconds(30))
                        .until(() ->
                                jdbc.queryForObject(
                                                """
                                                SELECT count(*) FROM pg_locks
                                                WHERE locktype = 'advisory' AND NOT granted
                                                AND database = (SELECT oid FROM pg_database
                                                                WHERE datname = current_database())
                                                """,
                                                Integer.class)
                                        == 2);
                try (var unlock = connection.prepareStatement("SELECT pg_advisory_unlock(?)")) {
                    unlock.setLong(1, AdministratorBootstrap.LOCK);
                    unlock.executeQuery().close();
                }
                for (var run : runs) {
                    run.get(30, TimeUnit.SECONDS);
                }
            }
            assertThat(jdbc.queryForObject("SELECT count(*) FROM siyana.users", Integer.class))
                    .isEqualTo(1);
            assertThat(
                            jdbc.queryForObject(
                                    """
                                    SELECT count(*) FROM siyana.user_roles AS r
                                    JOIN siyana.users AS u ON u.id = r.user_id
                                    WHERE r.role = 'ADMIN' AND u.must_change_password
                                    """,
                                    Integer.class))
                    .isEqualTo(1);
        } finally {
            dropDatabase(concurrent);
        }
        assertThat(output.getAll()).doesNotContain(secrets);
    }

    @Test
    void SOC07_administratorsCreateAccountsAndResetPasswords(CapturedOutput output)
            throws Exception {
        String database = createDatabase();
        String password = secret();
        var secrets = new ArrayList<String>(List.of(password));
        try (var context = start(database);
                var http = HttpClient.newHttpClient()) {
            var jdbc = jdbc(context);
            String api = api(context);
            String accounts = api + "admin/accounts";
            UUID admin = account(jdbc, "admin@example.invalid", password, "ADMIN");
            UUID technician = account(jdbc, "technician@example.invalid", password, "TECHNICIAN");
            var adminLogin = login(http, api, "mobile", "admin@example.invalid", password);
            assertThat(JsonPath.<Boolean>read(adminLogin.body(), "$.passwordChangeRequired"))
                    .isFalse();
            String adminToken = JsonPath.read(adminLogin.body(), "$.accessToken");
            String technicianToken =
                    JsonPath.read(
                            login(http, api, "mobile", "technician@example.invalid", password)
                                    .body(),
                            "$.accessToken");
            String created = "{\"email\":\"new.user@example.invalid\"}";

            assertProblem(send(http, "POST", accounts, null, created), 401, "SESSION_REJECTED");
            for (String body : List.of(created, "{")) {
                assertProblem(
                        send(http, "POST", accounts, technicianToken, body), 403, "ACCESS_DENIED");
            }
            assertThat(jdbc.queryForObject("SELECT count(*) FROM siyana.users", Integer.class))
                    .isEqualTo(2);

            var response =
                    send(
                            http,
                            "POST",
                            accounts,
                            adminToken,
                            "{\"email\":\"  New.User@Example.invalid \"}");
            assertThat(response.statusCode()).isEqualTo(201);
            assertThat(response.headers().firstValue("cache-control")).contains("no-store");
            String temporary = JsonPath.read(response.body(), "$.temporaryPassword");
            secrets.add(temporary);
            assertThat(temporary).hasSize(20).matches("[A-Za-z0-9_-]+");
            UUID user = UUID.fromString(JsonPath.read(response.body(), "$.id"));
            assertThat(JsonPath.<String>read(response.body(), "$.email"))
                    .isEqualTo("new.user@example.invalid");
            assertThat(JsonPath.<Boolean>read(response.body(), "$.enabled")).isTrue();
            assertThat(JsonPath.<List<String>>read(response.body(), "$.roles")).isEmpty();
            assertThat(JsonPath.<List<String>>read(response.body(), "$.siteIds")).isEmpty();
            var stored =
                    jdbc.queryForMap(
                            "SELECT password_hash, must_change_password FROM siyana.users WHERE id = ?",
                            user);
            assertThat(BCRYPT.matches(temporary, (String) stored.get("password_hash"))).isTrue();
            assertThat(stored.get("must_change_password")).isEqualTo(true);
            assertThat(
                            jdbc.queryForObject(
                                    "SELECT count(*) FROM siyana.users AS u WHERE strpos(CAST(u AS text), ?) > 0",
                                    Integer.class,
                                    temporary))
                    .isZero();
            var list = send(http, "GET", accounts, adminToken, null);
            assertThat(JsonPath.<List<String>>read(list.body(), "$[*].email"))
                    .contains("new.user@example.invalid");
            assertThat(list.body()).doesNotContain("assword", temporary);

            assertProblem(
                    send(
                            http,
                            "POST",
                            accounts,
                            adminToken,
                            "{\"email\":\"NEW.USER@example.invalid\"}"),
                    409,
                    "EMAIL_TAKEN");
            for (String invalid :
                    List.of(
                            "{",
                            "",
                            "[]",
                            "{}",
                            "{\"email\":\"invalid\"}",
                            "{\"email\":42}",
                            "{\"email\":null}",
                            "{\"email\":\"other@example.invalid\",\"roles\":[\"ADMIN\"]}",
                            "{\"email\":\"other@example.invalid\",\"email\":\"x@example.invalid\"}")) {
                assertProblem(
                        send(http, "POST", accounts, adminToken, invalid), 400, "INVALID_REQUEST");
            }
            assertThat(jdbc.queryForObject("SELECT count(*) FROM siyana.users", Integer.class))
                    .isEqualTo(3);

            // A reset revokes every session of the account and forces a change.
            var web = login(http, api, "web", "technician@example.invalid", password);
            String webCookie = refreshCookie(web);
            var mobile = login(http, api, "mobile", "technician@example.invalid", password);
            String mobileRefresh = JsonPath.read(mobile.body(), "$.refreshToken");
            String reset = accounts + "/" + technician + "/password-reset";
            assertProblem(send(http, "POST", reset, null, null), 401, "SESSION_REJECTED");
            assertProblem(
                    send(
                            http,
                            "POST",
                            accounts + "/" + admin + "/password-reset",
                            technicianToken,
                            null),
                    403,
                    "ACCESS_DENIED");
            assertThat(
                            BCRYPT.matches(
                                    password,
                                    jdbc.queryForObject(
                                            "SELECT password_hash FROM siyana.users WHERE id = ?",
                                            String.class,
                                            admin)))
                    .isTrue();
            assertProblem(
                    send(
                            http,
                            "POST",
                            accounts + "/" + UUID.randomUUID() + "/password-reset",
                            adminToken,
                            null),
                    404,
                    "ACCOUNT_NOT_FOUND");
            assertProblem(
                    send(http, "POST", accounts + "/not-a-uuid/password-reset", adminToken, null),
                    400,
                    "INVALID_REQUEST");

            var resetResponse = send(http, "POST", reset, adminToken, null);
            assertThat(resetResponse.statusCode()).isEqualTo(200);
            assertThat(resetResponse.headers().firstValue("cache-control")).contains("no-store");
            String resetPassword = JsonPath.read(resetResponse.body(), "$.temporaryPassword");
            secrets.add(resetPassword);
            assertThat(resetPassword).hasSize(20).isNotEqualTo(temporary);
            assertThat(
                            jdbc.queryForObject(
                                    "SELECT must_change_password FROM siyana.users WHERE id = ?",
                                    Boolean.class,
                                    technician))
                    .isTrue();
            for (String token :
                    List.of(
                            technicianToken,
                            JsonPath.<String>read(web.body(), "$.accessToken"),
                            JsonPath.<String>read(mobile.body(), "$.accessToken"))) {
                assertProblem(
                        send(http, "GET", api + "sites", token, null), 401, "SESSION_REJECTED");
            }
            assertProblem(refresh(http, api, "web", webCookie, null), 401, "SESSION_REJECTED");
            assertProblem(
                    refresh(http, api, "mobile", null, mobileRefresh), 401, "SESSION_REJECTED");
            assertProblem(
                    login(http, api, "mobile", "technician@example.invalid", password),
                    401,
                    "SESSION_REJECTED");
            var afterReset =
                    login(http, api, "mobile", "technician@example.invalid", resetPassword);
            assertThat(afterReset.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<Boolean>read(afterReset.body(), "$.passwordChangeRequired"))
                    .isTrue();
            // The administrator's own session is untouched.
            assertThat(send(http, "GET", accounts, adminToken, null).statusCode()).isEqualTo(200);
        } finally {
            dropDatabase(database);
        }
        assertThat(output.getAll()).doesNotContain(secrets);
    }

    @Test
    void SOC07_NFRSEC02_temporaryPasswordMustBeChangedBeforeAnyOtherRequest(CapturedOutput output)
            throws Exception {
        String database = createDatabase();
        String password = secret();
        String fresh = secret();
        var secrets = new ArrayList<String>(List.of(password, fresh));
        try (var context = start(database);
                var http = HttpClient.newHttpClient()) {
            var jdbc = jdbc(context);
            String api = api(context);
            String change = api + "auth/password";
            account(jdbc, "admin@example.invalid", password, "ADMIN");
            String adminToken =
                    JsonPath.read(
                            login(http, api, "mobile", "admin@example.invalid", password).body(),
                            "$.accessToken");
            var created =
                    send(
                            http,
                            "POST",
                            api + "admin/accounts",
                            adminToken,
                            "{\"email\":\"technician@example.invalid\"}");
            String temporary = JsonPath.read(created.body(), "$.temporaryPassword");
            secrets.add(temporary);
            UUID user = UUID.fromString(JsonPath.read(created.body(), "$.id"));
            send(
                    http,
                    "PUT",
                    api + "admin/accounts/" + user + "/roles",
                    adminToken,
                    "{\"roles\":[\"TECHNICIAN\"]}");

            var caller = login(http, api, "mobile", "technician@example.invalid", temporary);
            assertThat(caller.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<Boolean>read(caller.body(), "$.passwordChangeRequired")).isTrue();
            String token = JsonPath.read(caller.body(), "$.accessToken");
            String callerRefresh = JsonPath.read(caller.body(), "$.refreshToken");
            var web = login(http, api, "web", "technician@example.invalid", temporary);
            assertThat(JsonPath.<Boolean>read(web.body(), "$.passwordChangeRequired")).isTrue();
            var other = login(http, api, "mobile", "technician@example.invalid", temporary);
            var renewed =
                    refresh(
                            http,
                            api,
                            "mobile",
                            null,
                            JsonPath.read(other.body(), "$.refreshToken"));
            assertThat(JsonPath.<Boolean>read(renewed.body(), "$.passwordChangeRequired")).isTrue();
            String otherToken = JsonPath.read(renewed.body(), "$.accessToken");
            String otherRefresh = JsonPath.read(renewed.body(), "$.refreshToken");

            for (String route : List.of("admin/accounts", "sites", "sync/bootstrap", "equipment")) {
                assertProblem(
                        send(http, "GET", api + route, token, null),
                        403,
                        "PASSWORD_CHANGE_REQUIRED");
            }

            String valid = changeBody(temporary, fresh);
            assertProblem(send(http, "POST", change, null, valid), 401, "SESSION_REJECTED");
            assertProblem(send(http, "POST", change, "invalid", valid), 401, "SESSION_REJECTED");
            for (String invalid :
                    List.of(
                            "{",
                            "",
                            "{}",
                            "[]",
                            "{\"currentPassword\":\"%s\"}".formatted(temporary),
                            "{\"currentPassword\":\"%s\",\"newPassword\":42}".formatted(temporary),
                            "{\"currentPassword\":\"%s\",\"newPassword\":\"%s\",\"x\":1}"
                                    .formatted(temporary, fresh),
                            changeBody(" ", fresh))) {
                assertProblem(send(http, "POST", change, token, invalid), 400, "INVALID_REQUEST");
            }
            for (String weak :
                    List.of(secret().substring(0, 11), " ".repeat(12), "é".repeat(37), temporary)) {
                assertProblem(
                        send(http, "POST", change, token, changeBody(temporary, weak)),
                        400,
                        "PASSWORD_POLICY");
            }

            // Guesses of the current password share the login limit of the account.
            for (int attempt = 0; attempt < 5; attempt++) {
                assertProblem(
                        send(http, "POST", change, token, changeBody(secret(), fresh)),
                        400,
                        "CURRENT_PASSWORD_INVALID");
            }
            var throttled = send(http, "POST", change, token, valid);
            assertProblem(throttled, 429, "LOGIN_THROTTLED");
            assertThat(throttled.headers().firstValue("retry-after")).contains("60");
            jdbc.update("UPDATE siyana.login_attempts SET expires_at = now()");

            // A reset committed while the change waits on the account row wins.
            var dataSource = context.getBean(DataSource.class);
            String temporaryHash =
                    jdbc.queryForObject(
                            "SELECT password_hash FROM siyana.users WHERE id = ?",
                            String.class,
                            user);
            try (var pool = Executors.newSingleThreadExecutor();
                    var connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try (var update =
                        connection.prepareStatement(
                                "UPDATE siyana.users SET password_hash = ? WHERE id = ?")) {
                    update.setString(1, BCRYPT.encode(secret()));
                    update.setObject(2, user);
                    update.executeUpdate();
                }
                var racing =
                        CompletableFuture.supplyAsync(
                                () -> sendUnchecked(http, change, token, valid), pool);
                await().atMost(Duration.ofSeconds(30))
                        .until(() ->
                                jdbc.queryForObject(
                                                """
                                                SELECT count(*) FROM pg_stat_activity
                                                WHERE datname = current_database() AND wait_event_type = 'Lock'
                                                """,
                                                Integer.class)
                                        > 0);
                connection.commit();
                assertProblem(racing.get(30, TimeUnit.SECONDS), 401, "SESSION_REJECTED");
            }
            jdbc.update(
                    "UPDATE siyana.users SET password_hash = ? WHERE id = ?", temporaryHash, user);

            assertThat(send(http, "POST", change, token, valid).statusCode()).isEqualTo(204);
            assertThat(
                            jdbc.queryForObject(
                                    "SELECT must_change_password FROM siyana.users WHERE id = ?",
                                    Boolean.class,
                                    user))
                    .isFalse();
            assertThat(send(http, "GET", api + "sites", token, null).statusCode()).isEqualTo(200);
            assertThat(refresh(http, api, "mobile", null, callerRefresh).statusCode())
                    .isEqualTo(200);
            for (String revoked : List.of(otherToken, JsonPath.read(web.body(), "$.accessToken"))) {
                assertProblem(
                        send(http, "GET", api + "sites", revoked, null), 401, "SESSION_REJECTED");
            }
            assertProblem(
                    refresh(http, api, "mobile", null, otherRefresh), 401, "SESSION_REJECTED");
            assertProblem(
                    refresh(http, api, "web", refreshCookie(web), null), 401, "SESSION_REJECTED");
            assertProblem(
                    login(http, api, "mobile", "technician@example.invalid", temporary),
                    401,
                    "SESSION_REJECTED");
            var next = login(http, api, "mobile", "technician@example.invalid", fresh);
            assertThat(JsonPath.<Boolean>read(next.body(), "$.passwordChangeRequired")).isFalse();

            // A voluntary change uses the same route.
            String voluntary = secret();
            secrets.add(voluntary);
            assertThat(
                            send(
                                            http,
                                            "POST",
                                            change,
                                            JsonPath.read(next.body(), "$.accessToken"),
                                            changeBody(fresh, voluntary))
                                    .statusCode())
                    .isEqualTo(204);
            assertThat(
                            login(http, api, "mobile", "technician@example.invalid", voluntary)
                                    .statusCode())
                    .isEqualTo(200);
        } finally {
            dropDatabase(database);
        }
        assertThat(output.getAll()).doesNotContain(secrets);
    }

    private static String secret() {
        byte[] bytes = new byte[24];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String[] bootstrap(String email, String password) {
        return new String[] {
            "--siyana.bootstrap.admin-email=" + email,
            "--siyana.bootstrap.admin-password=" + password
        };
    }

    private static String createDatabase() {
        String database = "password_test_" + UUID.randomUUID().toString().replace("-", "");
        SERVER.execute("CREATE DATABASE " + database);
        return database;
    }

    private static void dropDatabase(String database) {
        SERVER.execute("DROP DATABASE IF EXISTS " + database + " WITH (FORCE)");
    }

    private static ConfigurableApplicationContext start(String database, String... extra) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        var arguments =
                new ArrayList<>(
                        List.of(
                                "--server.address=127.0.0.1",
                                "--server.port=0",
                                "--spring.datasource.url=" + BASE + database,
                                "--spring.datasource.username=siyana",
                                "--spring.datasource.password=siyana-test",
                                "--siyana.auth.signing-key="
                                        + Base64.getEncoder().encodeToString(key)));
        arguments.addAll(List.of(extra));
        return SpringApplication.run(
                SiyanaBackendApplication.class, arguments.toArray(String[]::new));
    }

    private static JdbcTemplate jdbc(ConfigurableApplicationContext context) {
        return context.getBean(JdbcTemplate.class);
    }

    private static String api(ConfigurableApplicationContext context) {
        return "http://127.0.0.1:"
                + ((WebServerApplicationContext) context).getWebServer().getPort()
                + "/api/v1/";
    }

    private static UUID account(JdbcTemplate jdbc, String email, String password, String role) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO siyana.users (id, email, password_hash) VALUES (?, ?, ?)",
                id,
                email,
                BCRYPT.encode(password));
        jdbc.update("INSERT INTO siyana.user_roles (user_id, role) VALUES (?, ?)", id, role);
        return id;
    }

    private static List<String> roles(JdbcTemplate jdbc, UUID account) {
        return jdbc.queryForList(
                "SELECT role FROM siyana.user_roles WHERE user_id = ?", String.class, account);
    }

    private static String changeBody(String current, String next) {
        return "{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(current, next);
    }

    private static HttpResponse<String> login(
            HttpClient http, String api, String client, String email, String password)
            throws Exception {
        return http.send(
                HttpRequest.newBuilder(URI.create(api + "auth/login"))
                        .header("Content-Type", "application/json")
                        .header("X-Siyana-Client", client)
                        .POST(
                                HttpRequest.BodyPublishers.ofString(
                                        "{\"email\":\"%s\",\"password\":\"%s\"}"
                                                .formatted(email, password)))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> refresh(
            HttpClient http, String api, String client, String cookie, String token)
            throws Exception {
        var request =
                HttpRequest.newBuilder(URI.create(api + "auth/refresh"))
                        .header("Content-Type", "application/json")
                        .header("X-Siyana-Client", client);
        if (cookie != null) {
            request.header("Cookie", cookie);
        }
        return http.send(
                request.POST(
                                HttpRequest.BodyPublishers.ofString(
                                        token == null
                                                ? ""
                                                : "{\"refreshToken\":\"%s\"}".formatted(token)))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static String refreshCookie(HttpResponse<String> response) {
        return response.headers().firstValue("set-cookie").orElseThrow().split(";", 2)[0];
    }

    private static HttpResponse<String> sendUnchecked(
            HttpClient http, String url, String token, String json) {
        try {
            return send(http, "POST", url, token, json);
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static HttpResponse<String> send(
            HttpClient http, String method, String url, String token, String json)
            throws Exception {
        var request = HttpRequest.newBuilder(URI.create(url));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (json != null) {
            request.header("Content-Type", "application/json");
        }
        return http.send(
                request.method(
                                method,
                                json == null
                                        ? HttpRequest.BodyPublishers.noBody()
                                        : HttpRequest.BodyPublishers.ofString(json))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static void assertProblem(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(response.headers().firstValue("content-type").orElseThrow())
                .startsWith("application/problem+json");
        assertThat(JsonPath.<String>read(response.body(), "$.code")).isEqualTo(code);
    }
}
