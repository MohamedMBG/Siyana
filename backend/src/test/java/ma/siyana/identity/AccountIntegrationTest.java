package ma.siyana.identity;

import static org.assertj.core.api.Assertions.assertThat;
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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import ma.siyana.SiyanaBackendApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.yaml.snakeyaml.Yaml;

class AccountIntegrationTest {
    private static final String PASSWORD = UUID.randomUUID().toString();
    private static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode(PASSWORD);

    @Test
    void SOC02_onlyAdministratorsManageCumulativeRolesAndOneAdministratorRemains()
            throws Exception {
        String base = "jdbc:postgresql://127.0.0.1:54329/";
        String database = "account_test_" + UUID.randomUUID().toString().replace("-", "");
        var server =
                new JdbcTemplate(
                        new DriverManagerDataSource(base + "postgres", "siyana", "siyana-test"));
        server.execute("CREATE DATABASE " + database);
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        try (var context =
                        SpringApplication.run(
                                SiyanaBackendApplication.class,
                                "--server.address=127.0.0.1",
                                "--server.port=0",
                                "--spring.datasource.url=" + base + database,
                                "--spring.datasource.username=siyana",
                                "--spring.datasource.password=siyana-test",
                                "--siyana.auth.signing-key="
                                        + Base64.getEncoder().encodeToString(key));
                var http = HttpClient.newHttpClient()) {
            verifyOpenApi(
                    context.getBean(
                            "requestMappingHandlerMapping", RequestMappingHandlerMapping.class));
            var jdbc = context.getBean(JdbcTemplate.class);
            String api =
                    "http://127.0.0.1:"
                            + ((WebServerApplicationContext) context).getWebServer().getPort()
                            + "/api/v1/";
            assertThat(
                            jdbc.queryForList(
                                    "SELECT code FROM siyana.roles ORDER BY code", String.class))
                    .containsExactly(
                            "ADMIN",
                            "MAINTENANCE_MANAGER",
                            "MANAGEMENT",
                            "OPERATOR",
                            "STOREKEEPER",
                            "TECHNICIAN");

            UUID admin = account(jdbc, "admin@example.invalid", "ADMIN");
            UUID manager = account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            UUID technician = account(jdbc, "technician@example.invalid");
            String adminToken = login(http, api, "admin@example.invalid");
            String managerToken = login(http, api, "manager@example.invalid");
            String technicianToken = login(http, api, "technician@example.invalid");
            String accounts = api + "admin/accounts";

            assertThat(send(http, "GET", accounts, null, null).statusCode()).isEqualTo(401);
            // Body errors are only reported to administrators.
            for (String body : List.of("{", "")) {
                assertThat(send(http, "PUT", roles(accounts, technician), null, body).statusCode())
                        .isEqualTo(401);
                assertProblem(
                        send(http, "PUT", roles(accounts, technician), managerToken, body),
                        403,
                        "ACCESS_DENIED");
            }
            for (String token : List.of(managerToken, technicianToken)) {
                assertProblem(send(http, "GET", accounts, token, null), 403, "ACCESS_DENIED");
                assertProblem(
                        send(
                                http,
                                "PUT",
                                roles(accounts, technician),
                                token,
                                "{\"roles\":[\"ADMIN\"]}"),
                        403,
                        "ACCESS_DENIED");
            }
            assertThat(roles(jdbc, technician)).isEmpty();

            var list = send(http, "GET", accounts, adminToken, null);
            assertThat(list.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<String>>read(list.body(), "$[*].email"))
                    .containsExactly(
                            "admin@example.invalid",
                            "manager@example.invalid",
                            "technician@example.invalid");
            assertThat(JsonPath.<List<String>>read(list.body(), "$[0].roles"))
                    .containsExactly("ADMIN");
            assertThat(JsonPath.<List<String>>read(list.body(), "$[2].roles")).isEmpty();
            assertThat(list.body()).doesNotContain("password");

            var cumulative =
                    send(
                            http,
                            "PUT",
                            roles(accounts, technician),
                            adminToken,
                            "{\"roles\":[\"OPERATOR\",\"TECHNICIAN\",\"OPERATOR\"]}");
            assertThat(cumulative.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<String>read(cumulative.body(), "$.id"))
                    .isEqualTo(technician.toString());
            assertThat(JsonPath.<List<String>>read(cumulative.body(), "$.roles"))
                    .containsExactly("TECHNICIAN", "OPERATOR");
            assertThat(roles(jdbc, technician)).containsExactlyInAnyOrder("TECHNICIAN", "OPERATOR");

            for (String invalid :
                    List.of(
                            "{\"roles\":[\"SUPERVISOR\"]}",
                            "{\"roles\":[\"technician\"]}",
                            "{\"roles\":[null]}",
                            "{\"roles\":\"ADMIN\"}",
                            "{\"roles\":[],\"enabled\":true}",
                            "{\"roles\":[\"ADMIN\"],\"roles\":[]}",
                            "[]",
                            "",
                            "{")) {
                assertProblem(
                        send(http, "PUT", roles(accounts, technician), adminToken, invalid),
                        400,
                        "INVALID_REQUEST");
            }
            assertProblem(
                    send(http, "PUT", accounts + "/not-a-uuid/roles", adminToken, "{\"roles\":[]}"),
                    400,
                    "INVALID_REQUEST");
            assertProblem(
                    send(
                            http,
                            "PUT",
                            roles(accounts, UUID.randomUUID()),
                            adminToken,
                            "{\"roles\":[]}"),
                    404,
                    "ACCOUNT_NOT_FOUND");
            assertThat(roles(jdbc, technician)).containsExactlyInAnyOrder("TECHNICIAN", "OPERATOR");

            assertProblem(
                    send(
                            http,
                            "PUT",
                            roles(accounts, admin),
                            adminToken,
                            "{\"roles\":[\"TECHNICIAN\"]}"),
                    409,
                    "LAST_ADMINISTRATOR");
            assertThat(roles(jdbc, admin)).containsExactly("ADMIN");

            // A disabled administrator does not keep the deployment administrable.
            UUID disabled = account(jdbc, "disabled@example.invalid", "ADMIN");
            jdbc.update("UPDATE siyana.users SET enabled = false WHERE id = ?", disabled);
            assertProblem(
                    send(http, "PUT", roles(accounts, admin), adminToken, "{\"roles\":[]}"),
                    409,
                    "LAST_ADMINISTRATOR");

            // Role changes apply to sessions that are already open.
            assertThat(
                            send(
                                            http,
                                            "PUT",
                                            roles(accounts, manager),
                                            adminToken,
                                            "{\"roles\":[\"ADMIN\",\"MAINTENANCE_MANAGER\"]}")
                                    .statusCode())
                    .isEqualTo(200);
            assertThat(send(http, "GET", accounts, managerToken, null).statusCode()).isEqualTo(200);
            assertThat(
                            send(http, "PUT", roles(accounts, admin), adminToken, "{\"roles\":[]}")
                                    .statusCode())
                    .isEqualTo(200);
            assertProblem(send(http, "GET", accounts, adminToken, null), 403, "ACCESS_DENIED");

            // A removal that waits on a concurrent one re-checks the remaining administrators.
            // Here the test holds the administrator rows, removes the manager's role and commits
            // while the request removing the second administrator is blocked on those rows.
            UUID second = account(jdbc, "second@example.invalid", "ADMIN");
            var dataSource = context.getBean(DataSource.class);
            try (var pool = Executors.newSingleThreadExecutor();
                    var connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try (var lock =
                        connection.prepareStatement(
                                "SELECT user_id FROM siyana.user_roles WHERE role = 'ADMIN' FOR UPDATE")) {
                    lock.executeQuery().close();
                }
                var removal =
                        CompletableFuture.supplyAsync(
                                () -> sendUnchecked(http, roles(accounts, second), managerToken),
                                pool);
                await().atMost(Duration.ofSeconds(30))
                        .until(() ->
                                jdbc.queryForObject(
                                                """
                                                SELECT count(*) FROM pg_stat_activity
                                                WHERE datname = current_database() AND wait_event_type = 'Lock'
                                                """,
                                                Integer.class)
                                        > 0);
                try (var delete =
                        connection.prepareStatement(
                                "DELETE FROM siyana.user_roles WHERE user_id = ? AND role = 'ADMIN'")) {
                    delete.setObject(1, manager);
                    delete.executeUpdate();
                }
                connection.commit();
                assertProblem(removal.get(30, TimeUnit.SECONDS), 409, "LAST_ADMINISTRATOR");
            }
            assertThat(roles(jdbc, second)).containsExactly("ADMIN");
            assertThat(
                            jdbc.queryForObject(
                                    """
                                    SELECT count(*) FROM siyana.user_roles AS r
                                    JOIN siyana.users AS u ON u.id = r.user_id
                                    WHERE r.role = 'ADMIN' AND u.enabled
                                    """,
                                    Integer.class))
                    .isEqualTo(1);
        } finally {
            server.execute("DROP DATABASE IF EXISTS " + database + " WITH (FORCE)");
        }
    }

    private static UUID account(JdbcTemplate jdbc, String email, String... roles) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO siyana.users (id, email, password_hash) VALUES (?, ?, ?)",
                id,
                email,
                PASSWORD_HASH);
        for (String role : roles) {
            jdbc.update("INSERT INTO siyana.user_roles (user_id, role) VALUES (?, ?)", id, role);
        }
        return id;
    }

    private static List<String> roles(JdbcTemplate jdbc, UUID account) {
        return jdbc.queryForList(
                "SELECT role FROM siyana.user_roles WHERE user_id = ?", String.class, account);
    }

    private static String roles(String accounts, UUID account) {
        return accounts + "/" + account + "/roles";
    }

    private static String login(HttpClient http, String api, String email) throws Exception {
        var response =
                http.send(
                        HttpRequest.newBuilder(URI.create(api + "auth/login"))
                                .header("Content-Type", "application/json")
                                .header("X-Siyana-Client", "mobile")
                                .POST(
                                        HttpRequest.BodyPublishers.ofString(
                                                "{\"email\":\"%s\",\"password\":\"%s\"}"
                                                        .formatted(email, PASSWORD)))
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        return JsonPath.read(response.body(), "$.accessToken");
    }

    private static HttpResponse<String> sendUnchecked(HttpClient http, String url, String token) {
        try {
            return send(http, "PUT", url, token, "{\"roles\":[]}");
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
        assertThat(JsonPath.<String>read(response.body(), "$.code")).isEqualTo(code);
    }

    private static void verifyOpenApi(RequestMappingHandlerMapping mappings) throws Exception {
        Map<String, Set<String>> routes =
                mappings.getHandlerMethods().entrySet().stream()
                        .filter(entry ->
                                entry.getKey()
                                        .getPatternValues()
                                        .iterator()
                                        .next()
                                        .matches(
                                                "/api/v1/(admin/.+|sites|work-orders.*|machines.*|intervention-requests.*|failure-episodes.*)"))
                        .collect(
                                Collectors.groupingBy(
                                        entry ->
                                                entry.getKey().getPatternValues().iterator().next(),
                                        Collectors.flatMapping(
                                                entry ->
                                                        entry
                                                                .getKey()
                                                                .getMethodsCondition()
                                                                .getMethods()
                                                                .stream()
                                                                .map(method ->
                                                                        method.name()
                                                                                .toLowerCase(
                                                                                        Locale
                                                                                                .ROOT)),
                                                Collectors.toSet())));
        var paths = new HashMap<Object, Object>();
        for (String file :
                List.of(
                        "admin.yml",
                        "structure.yml",
                        "work-orders.yml",
                        "machines.yml",
                        "requests.yml")) {
            try (var reader = Files.newBufferedReader(Path.of("..", "docs", "openapi", file))) {
                Map<?, ?> contract = new Yaml().load(reader);
                paths.putAll((Map<?, ?>) contract.get("paths"));
            }
        }
        assertThat(paths.keySet()).isEqualTo(routes.keySet());
        routes.forEach((path, methods) ->
                assertThat(((Map<?, ?>) paths.get(path)).keySet()).isEqualTo(methods));
    }
}
