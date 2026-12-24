package ma.siyana.assets;

import static ma.siyana.assets.SiteIntegrationTest.account;
import static ma.siyana.assets.SiteIntegrationTest.assertProblem;
import static ma.siyana.assets.SiteIntegrationTest.line;
import static ma.siyana.assets.SiteIntegrationTest.login;
import static ma.siyana.assets.SiteIntegrationTest.run;
import static ma.siyana.assets.SiteIntegrationTest.send;
import static ma.siyana.assets.SiteIntegrationTest.site;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.net.http.HttpClient;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class SiteScopeIntegrationTest {
    @Test
    void SOC02_callersOnlySeeTheirAuthorizedSitesAndLines() throws Exception {
        run((jdbc, http, api) -> {
            UUID casablanca = site(jdbc, "CAS");
            UUID rabat = site(jdbc, "RAB");
            UUID tangier = site(jdbc, "TNG");
            line(jdbc, casablanca, "CAS-L2");
            line(jdbc, casablanca, "CAS-L1");
            line(jdbc, rabat, "RAB-L1");
            line(jdbc, tangier, "TNG-L1");
            UUID admin = account(jdbc, "admin@example.invalid", "ADMIN");
            UUID technician = account(jdbc, "technician@example.invalid", "TECHNICIAN");
            UUID manager = account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            UUID roleless = account(jdbc, "roleless@example.invalid");
            assign(jdbc, technician, casablanca);
            assign(jdbc, manager, rabat);
            assign(jdbc, manager, casablanca);
            assign(jdbc, roleless, rabat);
            String adminToken = login(http, api, "admin@example.invalid");
            String technicianToken = login(http, api, "technician@example.invalid");
            String managerToken = login(http, api, "manager@example.invalid");
            String rolelessToken = login(http, api, "roleless@example.invalid");
            String sites = api + "sites";

            String technicianView = list(http, sites, technicianToken);
            assertThat(JsonPath.<List<String>>read(technicianView, "$[*].id"))
                    .containsExactly(casablanca.toString());
            assertThat(JsonPath.<List<String>>read(technicianView, "$[0].lines[*].code"))
                    .containsExactly("CAS-L1", "CAS-L2");
            assertThat(JsonPath.<String>read(technicianView, "$[0].name")).isEqualTo("CAS");

            String managerView = list(http, sites, managerToken);
            assertThat(JsonPath.<List<String>>read(managerView, "$[*].code"))
                    .containsExactly("CAS", "RAB");
            assertThat(JsonPath.<List<String>>read(managerView, "$[1].lines[*].code"))
                    .containsExactly("RAB-L1");

            // ADMIN administers every site but grants no business read (ADR-031).
            assertThat(JsonPath.<List<Object>>read(list(http, sites, adminToken), "$")).isEmpty();
            assign(jdbc, admin, tangier);
            assertThat(JsonPath.<List<String>>read(list(http, sites, adminToken), "$[*].code"))
                    .containsExactly("TNG");

            // Rights come from roles: an assigned site alone grants no read.
            assertProblem(send(http, "GET", sites, rolelessToken, null), 403, "ACCESS_DENIED");

            var unauthenticated = send(http, "GET", sites, null, null);
            assertProblem(unauthenticated, 401, "SESSION_REJECTED");
            assertThat(unauthenticated.headers().firstValue("WWW-Authenticate"))
                    .contains("Bearer realm=\"siyana\"");

            // Assignments are read on every request, so the open session follows a reassignment.
            assertThat(
                            send(
                                            http,
                                            "PUT",
                                            api + "admin/accounts/" + technician + "/sites",
                                            adminToken,
                                            "{\"siteIds\":[\"" + rabat + "\"]}")
                                    .statusCode())
                    .isEqualTo(200);
            assertThat(JsonPath.<List<String>>read(list(http, sites, technicianToken), "$[*].code"))
                    .containsExactly("RAB");

            jdbc.update("UPDATE siyana.users SET enabled = false WHERE id = ?", technician);
            assertProblem(send(http, "GET", sites, technicianToken, null), 401, "SESSION_REJECTED");
        });
    }

    private static void assign(JdbcTemplate jdbc, UUID account, UUID site) {
        jdbc.update(
                "INSERT INTO siyana.user_sites (user_id, site_id) VALUES (?, ?)", account, site);
    }

    private static String list(HttpClient http, String url, String token) throws Exception {
        var response = send(http, "GET", url, token, null);
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }
}
