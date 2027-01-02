package ma.siyana.preventive;

import static ma.siyana.assets.SiteIntegrationTest.account;
import static ma.siyana.assets.SiteIntegrationTest.assertProblem;
import static ma.siyana.assets.SiteIntegrationTest.assign;
import static ma.siyana.assets.SiteIntegrationTest.equipment;
import static ma.siyana.assets.SiteIntegrationTest.line;
import static ma.siyana.assets.SiteIntegrationTest.login;
import static ma.siyana.assets.SiteIntegrationTest.run;
import static ma.siyana.assets.SiteIntegrationTest.send;
import static ma.siyana.assets.SiteIntegrationTest.site;
import static ma.siyana.assets.SiteIntegrationTest.unassign;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PreventivePlanIntegrationTest {
    private static final String PLANS = "preventive-plans";
    private static final String RULE =
            "\"frequencyDays\":1,\"anchorDate\":\"2099-01-01\",\"checklist\":[\" Inspecter \",\"Nettoyer\"]";

    private record Api(HttpClient http, String url, String token) {
        HttpResponse<String> call(String method, String path, String body) throws Exception {
            return send(http, method, url + PLANS + path, token, body);
        }
    }

    private static String createBody(UUID machine) {
        return ("{\"equipmentId\":\"%s\"," + RULE + "}").formatted(machine);
    }

    @Test
    void PRE01_creationAndOrderedChecklistAndSiteScope() throws Exception {
        run((jdbc, http, url) -> {
            var here = site(jdbc, "CAS");
            var elsewhere = site(jdbc, "RAB");
            var machine = equipment(jdbc, here, line(jdbc, here, "CAS-1"));
            var foreign = equipment(jdbc, elsewhere, line(jdbc, elsewhere, "RAB-1"));
            var manager = account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            account(jdbc, "admin@example.invalid", "ADMIN");
            assign(jdbc, manager, here);
            var api = new Api(http, url, login(http, url, "manager@example.invalid"));
            var admin = new Api(http, url, login(http, url, "admin@example.invalid"));
            for (UUID outside : List.of(foreign, UUID.randomUUID())) {
                assertProblem(
                        api.call("POST", "", createBody(outside)), 404, "EQUIPMENT_NOT_FOUND");
            }
            var created = api.call("POST", "", createBody(machine));
            assertThat(created.statusCode()).isEqualTo(201);
            String id = JsonPath.read(created.body(), "$.id");
            assertThat(created.headers().firstValue("Location"))
                    .contains("/api/v1/" + PLANS + "/" + id);
            assertThat(JsonPath.<String>read(created.body(), "$.siteId"))
                    .isEqualTo(here.toString());
            assertThat(JsonPath.<List<String>>read(created.body(), "$.checklist"))
                    .containsExactly("Inspecter", "Nettoyer");
            assertThat(api.call("GET", "/" + id, null).body()).isEqualTo(created.body());
            var edited =
                    api.call(
                            "PUT",
                            "/" + id,
                            "{\"version\":0," + RULE.replace("2099-01-01", "2099-01-02") + "}");
            assertThat(edited.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<String>read(edited.body(), "$.anchorDate"))
                    .isEqualTo("2099-01-02");
            assertThat(api.call("POST", "", createBody(machine)).statusCode()).isEqualTo(201);
            assign(jdbc, manager, elsewhere);
            var hidden = api.call("POST", "", createBody(foreign));
            assertThat(hidden.statusCode()).isEqualTo(201);
            String hiddenId = JsonPath.read(hidden.body(), "$.id");
            unassign(jdbc, manager, elsewhere);
            var page = api.call("GET", "?limit=1", null).body();
            String cursor = JsonPath.read(page, "$.nextAfter");
            assertThat(JsonPath.<List<String>>read(page, "$.items[*].id")).containsExactly(cursor);
            assertThat(
                            JsonPath.<List<String>>read(
                                    api.call("GET", "?limit=1&after=" + cursor, null).body(),
                                    "$.items[*].id"))
                    .hasSize(1)
                    .doesNotContain(cursor, hiddenId);
            assertProblem(api.call("GET", "/" + hiddenId, null), 404, "PREVENTIVE_PLAN_NOT_FOUND");
            assertProblem(admin.call("GET", "", null), 403, "ACCESS_DENIED");
            assertProblem(admin.call("POST", "", "{}"), 403, "ACCESS_DENIED");
            for (String path : List.of("/" + id, "/" + id + "/deactivate")) {
                String method = path.endsWith("deactivate") ? "POST" : "PUT";
                String body =
                        path.endsWith("deactivate")
                                ? "{\"version\":0}"
                                : "{\"version\":0," + RULE + "}";
                assertProblem(admin.call(method, path, body), 403, "ACCESS_DENIED");
            }
            assertProblem(admin.call("GET", "/" + id, null), 403, "ACCESS_DENIED");
            unassign(jdbc, manager, here);
            assertThat(JsonPath.<List<?>>read(api.call("GET", "?limit=1", null).body(), "$.items"))
                    .isEmpty();
            assertProblem(api.call("GET", "/" + id, null), 404, "PREVENTIVE_PLAN_NOT_FOUND");
            assertProblem(
                    api.call("PUT", "/" + id, "{\"version\":0," + RULE + "}"),
                    404,
                    "PREVENTIVE_PLAN_NOT_FOUND");
            assertProblem(
                    api.call("POST", "/" + id + "/deactivate", "{\"version\":0}"),
                    404,
                    "PREVENTIVE_PLAN_NOT_FOUND");
        });
    }

    @Test
    void PRE01_validationAndVersionedScheduleChanges() throws Exception {
        run((jdbc, http, url) -> {
            var site = site(jdbc, "CAS");
            var machine = equipment(jdbc, site, line(jdbc, site, "CAS-1"));
            var manager = account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            assign(jdbc, manager, site);
            var api = new Api(http, url, login(http, url, "manager@example.invalid"));
            for (String invalid :
                    List.of(
                            createBody(machine).replace("2099-01-01", "2099-02-29"),
                            createBody(machine).replace("2099-01-01", "0000-01-01"),
                            createBody(machine).replace(":1,", ":0,"),
                            createBody(machine).replace(" Inspecter ", " "),
                            createBody(machine).replace(":1,", ":1,\"frequencyDays\":2,"))) {
                assertProblem(api.call("POST", "", invalid), 400, "INVALID_REQUEST");
            }

            var created =
                    api.call("POST", "", createBody(machine).replace("2099-01-01", "0001-01-01"));
            assertThat(created.statusCode()).isEqualTo(201);
            String id = JsonPath.read(created.body(), "$.id");
            String path = "/" + id;
            assertThat(
                            jdbc.queryForObject(
                                    "SELECT next_due_date = (created_at AT TIME ZONE 'Africa/Casablanca')::date FROM siyana.preventive_plans WHERE id = ?",
                                    Boolean.class,
                                    UUID.fromString(id)))
                    .isTrue();
            assertProblem(
                    api.call("PUT", path, "{\"version\":0," + RULE + "}"),
                    409,
                    "PREVENTIVE_PLAN_PENDING_DATES");
            var changed =
                    api.call(
                            "PUT",
                            path,
                            "{\"version\":0,\"frequencyDays\":1,\"anchorDate\":\"0001-01-01\",\"checklist\":[]}");
            assertThat(changed.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<?>>read(changed.body(), "$.checklist")).isEmpty();
            assertProblem(
                    api.call("POST", path + "/deactivate", "{\"version\":0}"),
                    409,
                    "VERSION_CONFLICT");
            var stopped = api.call("POST", path + "/deactivate", "{\"version\":1}");
            assertThat(stopped.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<Boolean>read(stopped.body(), "$.active")).isFalse();
            assertThat(api.call("POST", path + "/deactivate", "{\"version\":2}").body())
                    .isEqualTo(stopped.body());
            assertProblem(
                    api.call("PUT", path, "{\"version\":2," + RULE + "}"),
                    409,
                    "PREVENTIVE_PLAN_INACTIVE");
        });
    }
}
