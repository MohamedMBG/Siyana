package ma.siyana.assets;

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
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import ma.siyana.SiyanaBackendApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

public class SiteIntegrationTest {
    private static final String PASSWORD = UUID.randomUUID().toString();
    private static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode(PASSWORD);

    public interface Scenario {
        void run(JdbcTemplate jdbc, HttpClient http, String api) throws Exception;
    }

    public interface ContextScenario {
        void run(
                WebServerApplicationContext context, JdbcTemplate jdbc, HttpClient http, String api)
                throws Exception;
    }

    public interface Request {
        HttpResponse<String> send() throws Exception;
    }

    @Test
    void SOC03_machineMustUseALineOfItsOwnSite() throws Exception {
        run((jdbc, http, api) -> {
            UUID casablanca = site(jdbc, "CAS");
            UUID rabat = site(jdbc, "RAB");
            UUID casablancaLine = line(jdbc, casablanca, "CAS-L1");
            UUID rabatLine = line(jdbc, rabat, "RAB-L1");

            assertThatThrownBy(() -> equipment(jdbc, casablanca, rabatLine))
                    .isInstanceOf(DataIntegrityViolationException.class);
            equipment(jdbc, casablanca, casablancaLine);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM siyana.equipment", Integer.class))
                    .isEqualTo(1);
            // Codes and names are stored trimmed and non-blank whatever the write path.
            for (String[] invalid :
                    List.of(
                            new String[] {"", "Site"},
                            new String[] {" X", "Site"},
                            new String[] {"X", " "})) {
                assertThatThrownBy(() ->
                                jdbc.update(
                                        "INSERT INTO siyana.sites (id, code, name) VALUES (?, ?, ?)",
                                        UUID.randomUUID(),
                                        invalid[0],
                                        invalid[1]))
                        .isInstanceOf(DataIntegrityViolationException.class);
            }
        });
    }

    @Test
    void SOC03_administratorsCreateSitesLinesAndAssignAccounts() throws Exception {
        run((jdbc, http, api) -> {
            account(jdbc, "admin@example.invalid", "ADMIN");
            account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            UUID technician = account(jdbc, "technician@example.invalid");
            String adminToken = login(http, api, "admin@example.invalid");
            String managerToken = login(http, api, "manager@example.invalid");
            String technicianToken = login(http, api, "technician@example.invalid");
            String sites = api + "admin/sites";
            String technicianSites = api + "admin/accounts/" + technician + "/sites";

            var created =
                    send(
                            http,
                            "POST",
                            sites,
                            adminToken,
                            "{\"code\":\" RAB \",\"name\":\" Usine de Rabat \"}");
            assertThat(created.statusCode()).isEqualTo(201);
            assertThat(JsonPath.<String>read(created.body(), "$.code")).isEqualTo("RAB");
            assertThat(JsonPath.<String>read(created.body(), "$.name")).isEqualTo("Usine de Rabat");
            assertThat(JsonPath.<List<Object>>read(created.body(), "$.lines")).isEmpty();
            UUID rabat = UUID.fromString(JsonPath.read(created.body(), "$.id"));
            String rabatLines = sites + "/" + rabat + "/lines";

            var unauthenticated = send(http, "GET", sites, null, null);
            assertProblem(unauthenticated, 401, "SESSION_REJECTED");
            assertThat(unauthenticated.headers().firstValue("WWW-Authenticate"))
                    .contains("Bearer realm=\"siyana\"");
            for (String token : List.of(managerToken, technicianToken)) {
                assertProblem(send(http, "GET", sites, token, null), 403, "ACCESS_DENIED");
                assertProblem(
                        send(http, "POST", sites, token, "{\"code\":\"X\",\"name\":\"X\"}"),
                        403,
                        "ACCESS_DENIED");
                assertProblem(
                        send(http, "POST", rabatLines, token, "{\"code\":\"X\",\"name\":\"X\"}"),
                        403,
                        "ACCESS_DENIED");
                assertProblem(
                        send(
                                http,
                                "PUT",
                                technicianSites,
                                token,
                                "{\"siteIds\":[\"" + rabat + "\"]}"),
                        403,
                        "ACCESS_DENIED");
            }
            // Body errors are only reported to administrators.
            for (String url : List.of(sites, rabatLines, technicianSites)) {
                String method = url.equals(technicianSites) ? "PUT" : "POST";
                for (String body : List.of("{", "")) {
                    assertProblem(send(http, method, url, null, body), 401, "SESSION_REJECTED");
                    assertProblem(
                            send(http, method, url, managerToken, body), 403, "ACCESS_DENIED");
                }
            }
            assertThat(count(jdbc, "sites")).isEqualTo(1);
            assertThat(count(jdbc, "production_lines")).isZero();
            assertThat(count(jdbc, "user_sites")).isZero();

            var casablanca =
                    send(
                            http,
                            "POST",
                            sites,
                            adminToken,
                            "{\"code\":\"CAS\",\"name\":\"Usine de Casablanca\"}");
            assertThat(casablanca.statusCode()).isEqualTo(201);
            UUID casablancaId = UUID.fromString(JsonPath.read(casablanca.body(), "$.id"));
            for (String code : List.of("RAB-L2", "RAB-L1")) {
                var line =
                        send(
                                http,
                                "POST",
                                rabatLines,
                                adminToken,
                                "{\"code\":\"%s\",\"name\":\"Ligne %s\"}".formatted(code, code));
                assertThat(line.statusCode()).isEqualTo(201);
                assertThat(JsonPath.<String>read(line.body(), "$.code")).isEqualTo(code);
                assertThat(JsonPath.<String>read(line.body(), "$.siteId"))
                        .isEqualTo(rabat.toString());
            }

            var list = send(http, "GET", sites, adminToken, null);
            assertThat(list.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<String>>read(list.body(), "$[*].code"))
                    .containsExactly("CAS", "RAB");
            assertThat(JsonPath.<List<Object>>read(list.body(), "$[0].lines")).isEmpty();
            assertThat(JsonPath.<List<String>>read(list.body(), "$[1].lines[*].code"))
                    .containsExactly("RAB-L1", "RAB-L2");
            assertThat(JsonPath.<String>read(list.body(), "$[1].lines[0].name"))
                    .isEqualTo("Ligne RAB-L1");

            assertProblem(
                    send(http, "POST", sites, adminToken, "{\"code\":\"CAS\",\"name\":\"Autre\"}"),
                    409,
                    "SITE_CODE_TAKEN");
            // Line codes are unique across the company, not only within a site.
            assertProblem(
                    send(
                            http,
                            "POST",
                            sites + "/" + casablancaId + "/lines",
                            adminToken,
                            "{\"code\":\"RAB-L1\",\"name\":\"Autre\"}"),
                    409,
                    "LINE_CODE_TAKEN");

            for (String invalid :
                    List.of(
                            "{\"code\":\"\",\"name\":\"Nom\"}",
                            "{\"code\":\"   \",\"name\":\"Nom\"}",
                            "{\"code\":\"N\",\"name\":\" \"}",
                            "{\"code\":\"" + "C".repeat(33) + "\",\"name\":\"Nom\"}",
                            "{\"code\":\"N\",\"name\":\"" + "n".repeat(161) + "\"}",
                            "{\"code\":\"N\\u0007\",\"name\":\"Nom\"}",
                            "{\"code\":\"N\",\"name\":\"Nom\\nsuite\"}",
                            "{\"code\":1,\"name\":\"Nom\"}",
                            "{\"code\":\"N\",\"name\":null}",
                            "{\"code\":\"N\"}",
                            "{\"code\":\"N\",\"name\":\"Nom\",\"enabled\":true}",
                            "{\"code\":\"N\",\"code\":\"M\",\"name\":\"Nom\"}",
                            "",
                            "[]",
                            "{")) {
                for (String url : List.of(sites, rabatLines)) {
                    assertProblem(
                            send(http, "POST", url, adminToken, invalid), 400, "INVALID_REQUEST");
                }
            }
            assertProblem(
                    send(
                            http,
                            "POST",
                            sites + "/not-a-uuid/lines",
                            adminToken,
                            "{\"code\":\"N\",\"name\":\"Nom\"}"),
                    400,
                    "INVALID_REQUEST");
            assertProblem(
                    send(
                            http,
                            "POST",
                            sites + "/" + UUID.randomUUID() + "/lines",
                            adminToken,
                            "{\"code\":\"N\",\"name\":\"Nom\"}"),
                    404,
                    "SITE_NOT_FOUND");
            assertThat(count(jdbc, "sites")).isEqualTo(2);
            assertThat(count(jdbc, "production_lines")).isEqualTo(2);

            // Limits count characters, not UTF-16 units.
            assertThat(
                            send(
                                            http,
                                            "POST",
                                            sites,
                                            adminToken,
                                            "{\"code\":\"%s\",\"name\":\"%s\"}"
                                                    .formatted(
                                                            "C".repeat(32),
                                                            "\uD83C\uDFED".repeat(160)))
                                    .statusCode())
                    .isEqualTo(201);

            var assigned =
                    send(
                            http,
                            "PUT",
                            technicianSites,
                            adminToken,
                            "{\"siteIds\":[\"%s\",\"%s\",\"%s\"]}"
                                    .formatted(rabat, casablancaId, rabat));
            assertThat(assigned.statusCode()).isEqualTo(200);
            List<String> expected =
                    Stream.of(rabat, casablancaId).map(UUID::toString).sorted().toList();
            assertThat(JsonPath.<List<String>>read(assigned.body(), "$.siteIds"))
                    .containsExactlyElementsOf(expected);
            var accounts = send(http, "GET", api + "admin/accounts", adminToken, null);
            assertThat(JsonPath.<List<String>>read(accounts.body(), "$[*].email"))
                    .containsExactly(
                            "admin@example.invalid",
                            "manager@example.invalid",
                            "technician@example.invalid");
            assertThat(JsonPath.<List<String>>read(accounts.body(), "$[2].siteIds"))
                    .containsExactlyElementsOf(expected);
            assertThat(JsonPath.<List<String>>read(accounts.body(), "$[0].siteIds")).isEmpty();

            assertProblem(
                    send(
                            http,
                            "PUT",
                            technicianSites,
                            adminToken,
                            "{\"siteIds\":[\"%s\",\"%s\"]}"
                                    .formatted(casablancaId, UUID.randomUUID())),
                    404,
                    "SITE_NOT_FOUND");
            assertProblem(
                    send(
                            http,
                            "PUT",
                            api + "admin/accounts/" + UUID.randomUUID() + "/sites",
                            adminToken,
                            "{\"siteIds\":[]}"),
                    404,
                    "ACCOUNT_NOT_FOUND");
            for (String invalid :
                    List.of(
                            "{\"siteIds\":[\"not-a-uuid\"]}",
                            "{\"siteIds\":[null]}",
                            "{\"siteIds\":[1]}",
                            "{\"siteIds\":\"" + rabat + "\"}",
                            "{\"siteIds\":[],\"roles\":[]}",
                            "{\"siteIds\":[],\"siteIds\":[]}",
                            "",
                            "[]",
                            "{")) {
                assertProblem(
                        send(http, "PUT", technicianSites, adminToken, invalid),
                        400,
                        "INVALID_REQUEST");
            }
            assertThat(
                            jdbc.queryForList(
                                    "SELECT CAST(site_id AS text) FROM siyana.user_sites"
                                            + " WHERE user_id = ? ORDER BY site_id",
                                    String.class,
                                    technician))
                    .containsExactlyElementsOf(expected);

            var cleared = send(http, "PUT", technicianSites, adminToken, "{\"siteIds\":[]}");
            assertThat(cleared.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<String>>read(cleared.body(), "$.siteIds")).isEmpty();
            assertThat(count(jdbc, "user_sites")).isZero();
        });
    }

    public static void run(Scenario scenario) throws Exception {
        runWithContext((context, jdbc, http, api) -> scenario.run(jdbc, http, api));
    }

    public static void runWithContext(ContextScenario scenario) throws Exception {
        String base = "jdbc:postgresql://127.0.0.1:54329/";
        String database = "site_test_" + UUID.randomUUID().toString().replace("-", "");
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
            scenario.run(
                    (WebServerApplicationContext) context,
                    context.getBean(JdbcTemplate.class),
                    http,
                    "http://127.0.0.1:"
                            + ((WebServerApplicationContext) context).getWebServer().getPort()
                            + "/api/v1/");
        } finally {
            server.execute("DROP DATABASE IF EXISTS " + database + " WITH (FORCE)");
        }
    }

    public static UUID site(JdbcTemplate jdbc, String code) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO siyana.sites (id, code, name) VALUES (?, ?, ?)", id, code, code);
        return id;
    }

    public static UUID line(JdbcTemplate jdbc, UUID site, String code) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO siyana.production_lines (id, site_id, code, name) VALUES (?, ?, ?, ?)",
                id,
                site,
                code,
                code);
        return id;
    }

    public static void assign(JdbcTemplate jdbc, UUID account, UUID site) {
        jdbc.update(
                "INSERT INTO siyana.user_sites (user_id, site_id) VALUES (?, ?)", account, site);
    }

    public static void unassign(JdbcTemplate jdbc, UUID account, UUID site) {
        jdbc.update(
                "DELETE FROM siyana.user_sites WHERE user_id = ? AND site_id = ?", account, site);
    }

    /**
     * Removes a site assignment in a transaction left open while the request runs on another
     * thread, commits once the request waits on a lock, and returns its response.
     */
    public static HttpResponse<String> sendDuringSiteRemoval(
            JdbcTemplate jdbc, UUID account, UUID site, Request request) throws Exception {
        return sendDuringDelete(
                jdbc,
                "DELETE FROM siyana.user_sites WHERE user_id = ? AND site_id = ?",
                request,
                account,
                site);
    }

    /** Same as {@link #sendDuringSiteRemoval} for any statement that deletes exactly one row. */
    public static HttpResponse<String> sendDuringDelete(
            JdbcTemplate jdbc, String statement, Request request, Object... parameters)
            throws Exception {
        try (var pool = Executors.newSingleThreadExecutor();
                var connection = jdbc.getDataSource().getConnection()) {
            connection.setAutoCommit(false);
            try (var delete = connection.prepareStatement(statement)) {
                for (int index = 0; index < parameters.length; index++) {
                    delete.setObject(index + 1, parameters[index]);
                }
                assertThat(delete.executeUpdate()).isEqualTo(1);
            }
            var response =
                    CompletableFuture.supplyAsync(
                            () -> {
                                try {
                                    return request.send();
                                } catch (Exception failure) {
                                    throw new CompletionException(failure);
                                }
                            },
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
            connection.commit();
            return response.get(30, TimeUnit.SECONDS);
        }
    }

    /** Inserts a fictional machine whose code is derived from its generated id. */
    public static UUID equipment(JdbcTemplate jdbc, UUID site, UUID line) {
        UUID id = UUID.randomUUID();
        String code = id.toString().replace("-", "");
        jdbc.update(
                """
                INSERT INTO siyana.equipment
                    (id, site_id, line_id, code, name, criticality, state, location)
                VALUES (?, ?, ?, ?, ?, 'MEDIUM', 'IN_SERVICE', 'Atelier fictif')
                """,
                id,
                site,
                line,
                code,
                "Machine " + code);
        return id;
    }

    private static int count(JdbcTemplate jdbc, String table) {
        return jdbc.queryForObject("SELECT count(*) FROM siyana." + table, Integer.class);
    }

    public static UUID account(JdbcTemplate jdbc, String email, String... roles) {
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

    public static String login(HttpClient http, String api, String email) throws Exception {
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

    public static HttpResponse<String> send(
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

    public static void assertProblem(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(JsonPath.<String>read(response.body(), "$.code")).isEqualTo(code);
    }
}
