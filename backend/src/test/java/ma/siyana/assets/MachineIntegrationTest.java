package ma.siyana.assets;

import static ma.siyana.assets.SiteIntegrationTest.account;
import static ma.siyana.assets.SiteIntegrationTest.assertProblem;
import static ma.siyana.assets.SiteIntegrationTest.assign;
import static ma.siyana.assets.SiteIntegrationTest.line;
import static ma.siyana.assets.SiteIntegrationTest.login;
import static ma.siyana.assets.SiteIntegrationTest.run;
import static ma.siyana.assets.SiteIntegrationTest.send;
import static ma.siyana.assets.SiteIntegrationTest.sendDuringSiteRemoval;
import static ma.siyana.assets.SiteIntegrationTest.site;
import static ma.siyana.assets.SiteIntegrationTest.unassign;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.net.http.HttpClient;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import tools.jackson.databind.json.JsonMapper;

class MachineIntegrationTest {
    private static final String PUMP =
            """
            {"lineId":"%s","code":" pmp-01 ","name":" Pompe de relevage ","model":"CR 32-2",
             "serialNumber":"SN-0001","criticality":"HIGH","state":"IN_SERVICE",
             "location":" Atelier nord "}\
            """;

    @Test
    void EQ01_managersCreateReadAndUpdateMachineRecordsWithUniqueCodes() throws Exception {
        run((jdbc, http, api) -> {
            UUID site = site(jdbc, "CAS");
            UUID line = line(jdbc, site, "CAS-L1");
            UUID manager = account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            assign(jdbc, manager, site);
            String token = login(http, api, "manager@example.invalid");
            String machines = api + "machines";

            var created = send(http, "POST", machines, token, PUMP.formatted(line));
            assertThat(created.statusCode()).isEqualTo(201);
            String id = JsonPath.read(created.body(), "$.id");
            String machine = machines + "/" + id;
            assertThat(JsonPath.<Map<String, Object>>read(created.body(), "$"))
                    .isEqualTo(
                            record(
                                    id,
                                    site,
                                    line,
                                    "pmp-01",
                                    "Pompe de relevage",
                                    "CR 32-2",
                                    "SN-0001",
                                    "HIGH",
                                    "IN_SERVICE",
                                    "Atelier nord",
                                    0));
            assertThat(send(http, "GET", machine, token, null).body()).isEqualTo(created.body());

            // Model and serial number are optional; they come back as null.
            var minimal =
                    send(
                            http,
                            "POST",
                            machines,
                            token,
                            """
                            {"lineId":"%s","code":"CMP-01","name":"Compresseur","model":null,
                             "criticality":"LOW","state":"OUT_OF_SERVICE","location":"Atelier sud"}\
                            """
                                    .formatted(line));
            assertThat(minimal.statusCode()).isEqualTo(201);
            assertThat(JsonPath.<Object>read(minimal.body(), "$.model")).isNull();
            assertThat(JsonPath.<Object>read(minimal.body(), "$.serialNumber")).isNull();

            // The business code is unique whatever its letter case.
            for (String code : List.of("pmp-01", "PMP-01", " Pmp-01 ")) {
                assertProblem(
                        send(
                                http,
                                "POST",
                                machines,
                                token,
                                PUMP.formatted(line).replace(" pmp-01 ", code)),
                        409,
                        "EQUIPMENT_CODE_TAKEN");
            }
            assertThat(count(jdbc)).isEqualTo(2);

            String update =
                    """
                    {"code":"PMP-01","name":"Pompe de relevage 2","serialNumber":"SN-0002",
                     "criticality":"MEDIUM","state":"OUT_OF_SERVICE","location":"Atelier est",
                     "version":%d}\
                    """;
            var updated = send(http, "PUT", machine, token, update.formatted(0));
            assertThat(updated.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<Map<String, Object>>read(updated.body(), "$"))
                    .isEqualTo(
                            record(
                                    id,
                                    site,
                                    line,
                                    "PMP-01",
                                    "Pompe de relevage 2",
                                    null,
                                    "SN-0002",
                                    "MEDIUM",
                                    "OUT_OF_SERVICE",
                                    "Atelier est",
                                    1));
            assertThat(send(http, "GET", machine, token, null).body()).isEqualTo(updated.body());

            // A stale version is refused with the current one and changes nothing.
            var stale = send(http, "PUT", machine, token, update.formatted(0));
            assertProblem(stale, 409, "VERSION_CONFLICT");
            assertThat(JsonPath.<Integer>read(stale.body(), "$.currentVersion")).isEqualTo(1);
            assertProblem(
                    send(http, "PUT", machine, token, update.formatted(2)),
                    409,
                    "VERSION_CONFLICT");
            assertProblem(
                    send(
                            http,
                            "PUT",
                            machine,
                            token,
                            update.formatted(1).replace("\"PMP-01\"", "\"cmp-01\"")),
                    409,
                    "EQUIPMENT_CODE_TAKEN");
            assertThat(send(http, "GET", machine, token, null).body()).isEqualTo(updated.body());

            // Each committed change keeps its author, the resulting state and nothing else.
            var events =
                    jdbc.queryForList(
                            """
                            SELECT actor_id, action, resource_type, CAST(resource_id AS text) AS resource,
                                   CAST(details AS text) AS details
                            FROM siyana.audit_events ORDER BY id
                            """);
            assertThat(events)
                    .extracting(event -> event.get("action"))
                    .containsExactly("EQUIPMENT_CREATED", "EQUIPMENT_CREATED", "EQUIPMENT_UPDATED");
            assertThat(events)
                    .allSatisfy(event -> {
                        assertThat(event.get("actor_id")).isEqualTo(manager);
                        assertThat(event.get("resource_type")).isEqualTo("EQUIPMENT");
                    });
            var last = events.getLast();
            assertThat(last.get("resource")).isEqualTo(id);
            Map<String, Object> expected = new HashMap<>(record(updated.body()));
            expected.remove("id");
            assertThat(JsonPath.<Map<String, Object>>read(last.get("details").toString(), "$"))
                    .isEqualTo(expected);

            // Machine events are business data: the administration trail does not serve them.
            account(jdbc, "admin@example.invalid", "ADMIN");
            var trail =
                    send(
                            http,
                            "GET",
                            api + "admin/audit-events",
                            login(http, api, "admin@example.invalid"),
                            null);
            assertThat(trail.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<Object>>read(trail.body(), "$.items")).isEmpty();
        });
    }

    @Test
    void EQ01_incompleteOrInvalidRecordsAreRefusedWithoutChange() throws Exception {
        run((jdbc, http, api) -> {
            UUID site = site(jdbc, "CAS");
            UUID line = line(jdbc, site, "CAS-L1");
            UUID manager = account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            assign(jdbc, manager, site);
            String token = login(http, api, "manager@example.invalid");
            String machines = api + "machines";
            String valid = PUMP.formatted(line);
            var created = send(http, "POST", machines, token, valid);
            String machine = machines + "/" + JsonPath.read(created.body(), "$.id");
            String validUpdate = valid.replace("\"lineId\":\"" + line + "\"", "\"version\":0");

            var invalid = new ArrayList<String>();
            for (String field :
                    List.of("code", "name", "criticality", "state", "location", "lineId")) {
                Map<String, Object> body = new HashMap<>(record(valid));
                body.remove(field);
                invalid.add(json(body));
                body.put(field, null);
                invalid.add(json(body));
                body.put(field, "   ");
                invalid.add(json(body));
                body.put(field, 1);
                invalid.add(json(body));
            }
            for (var change :
                    List.of(
                            Map.entry("code", "C".repeat(33)),
                            Map.entry("code", "C\u0007"),
                            Map.entry("name", "n".repeat(161)),
                            Map.entry("model", "m".repeat(161)),
                            Map.entry("model", " "),
                            Map.entry("serialNumber", "s".repeat(65)),
                            Map.entry("serialNumber", ""),
                            Map.entry("location", "l".repeat(161)),
                            Map.entry("location", "Atelier\nnord"),
                            Map.entry("criticality", "CRITICAL"),
                            Map.entry("criticality", "high"),
                            Map.entry("state", "ARCHIVED"),
                            Map.entry("lineId", "not-a-uuid"),
                            Map.entry("siteId", site.toString()),
                            Map.entry("version", 0))) {
                Map<String, Object> body = new HashMap<>(record(valid));
                body.put(change.getKey(), change.getValue());
                invalid.add(json(body));
            }
            invalid.addAll(List.of(valid.replace("{", "{\"code\":\"X\","), "", "[]", "{", "{}"));
            for (String body : invalid) {
                assertProblem(send(http, "POST", machines, token, body), 400, "INVALID_REQUEST");
            }

            for (String body :
                    List.of(
                            validUpdate.replace("\"version\":0", "\"version\":-1"),
                            validUpdate.replace("\"version\":0", "\"version\":\"0\""),
                            validUpdate.replace("\"version\":0", "\"version\":0.5"),
                            validUpdate.replace("\"version\":0", "\"version\":null"),
                            validUpdate.replace("\"version\":0,", ""),
                            validUpdate.replace("\"version\":0", "\"version\":0,\"lineId\":null"),
                            validUpdate.replace("\"HIGH\"", "\"URGENT\""),
                            validUpdate.replace("\" pmp-01 \"", "\"\""))) {
                assertProblem(send(http, "PUT", machine, token, body), 400, "INVALID_REQUEST");
            }
            assertProblem(
                    send(http, "PUT", machines + "/not-a-uuid", token, validUpdate),
                    400,
                    "INVALID_REQUEST");
            assertThat(count(jdbc)).isEqualTo(1);
            assertThat(send(http, "GET", machine, token, null).body()).isEqualTo(created.body());
            assertThat(
                            jdbc.queryForObject(
                                    "SELECT count(*) FROM siyana.audit_events", Integer.class))
                    .isEqualTo(1);

            // Limits count characters, not UTF-16 units.
            assertThat(
                            send(
                                            http,
                                            "POST",
                                            machines,
                                            token,
                                            valid.replace(" pmp-01 ", "C".repeat(32))
                                                    .replace(
                                                            " Pompe de relevage ",
                                                            "\uD83C\uDFED".repeat(160)))
                                    .statusCode())
                    .isEqualTo(201);
        });
    }

    @Test
    void EQ01_rolesAndSitesLimitWhoManagesAndReadsMachineRecords() throws Exception {
        run((jdbc, http, api) -> {
            UUID casablanca = site(jdbc, "CAS");
            UUID rabat = site(jdbc, "RAB");
            UUID casablancaLine = line(jdbc, casablanca, "CAS-L1");
            UUID rabatLine = line(jdbc, rabat, "RAB-L1");
            UUID manager = account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            UUID rabatManager = account(jdbc, "rab.manager@example.invalid", "MAINTENANCE_MANAGER");
            assign(jdbc, manager, casablanca);
            assign(jdbc, rabatManager, rabat);
            String token = login(http, api, "manager@example.invalid");
            String rabatToken = login(http, api, "rab.manager@example.invalid");
            String machines = api + "machines";
            var created = send(http, "POST", machines, token, PUMP.formatted(casablancaLine));
            String id = JsonPath.read(created.body(), "$.id");
            String machine = machines + "/" + id;
            String update =
                    PUMP.formatted(casablancaLine)
                            .replace("\"lineId\":\"" + casablancaLine + "\"", "\"version\":0");

            // Every role reads; only the operator is limited to the minimal read.
            for (String role : List.of("ADMIN", "TECHNICIAN", "STOREKEEPER", "MANAGEMENT")) {
                String reader = role.toLowerCase(Locale.ROOT) + "@example.invalid";
                assign(jdbc, account(jdbc, reader, role), casablanca);
                String readerToken = login(http, api, reader);
                assertThat(send(http, "GET", machine, readerToken, null).body())
                        .isEqualTo(created.body());
                assertThat(send(http, "GET", machines, readerToken, null).body())
                        .isEqualTo("[" + created.body() + "]");
                for (var write : List.of(Map.entry("POST", machines), Map.entry("PUT", machine))) {
                    // Body errors are only reported to managers.
                    for (String body : List.of(PUMP.formatted(casablancaLine), update, "{")) {
                        assertProblem(
                                send(http, write.getKey(), write.getValue(), readerToken, body),
                                403,
                                "ACCESS_DENIED");
                    }
                }
            }
            assign(jdbc, account(jdbc, "operator@example.invalid", "OPERATOR"), casablanca);
            String operatorToken = login(http, api, "operator@example.invalid");
            Map<String, Object> summary =
                    Map.of(
                            "id",
                            id,
                            "siteId",
                            casablanca.toString(),
                            "lineId",
                            casablancaLine.toString(),
                            "code",
                            "pmp-01",
                            "name",
                            "Pompe de relevage");
            assertThat(record(send(http, "GET", machine, operatorToken, null).body()))
                    .isEqualTo(summary);
            assertThat(
                            JsonPath.<List<Map<String, Object>>>read(
                                    send(http, "GET", machines, operatorToken, null).body(), "$"))
                    .containsExactly(summary);
            assertProblem(
                    send(http, "POST", machines, operatorToken, PUMP.formatted(casablancaLine)),
                    403,
                    "ACCESS_DENIED");
            assign(
                    jdbc,
                    account(jdbc, "both@example.invalid", "OPERATOR", "TECHNICIAN"),
                    casablanca);
            assertThat(
                            send(
                                            http,
                                            "GET",
                                            machine,
                                            login(http, api, "both@example.invalid"),
                                            null)
                                    .body())
                    .isEqualTo(created.body());
            assign(jdbc, account(jdbc, "roleless@example.invalid"), casablanca);
            String rolelessToken = login(http, api, "roleless@example.invalid");
            assertProblem(send(http, "GET", machine, rolelessToken, null), 403, "ACCESS_DENIED");
            assertProblem(send(http, "GET", machines, rolelessToken, null), 403, "ACCESS_DENIED");
            for (var call :
                    List.of(
                            Map.entry("GET", machine),
                            Map.entry("GET", machines),
                            Map.entry("POST", machines),
                            Map.entry("PUT", machine))) {
                assertProblem(
                        send(http, call.getKey(), call.getValue(), null, "{"),
                        401,
                        "SESSION_REJECTED");
            }

            // Another site's machine or line gets the same answer as an unknown id.
            String unknownId = UUID.randomUUID().toString();
            var unknown = send(http, "GET", machines + "/" + unknownId, rabatToken, null);
            assertProblem(unknown, 404, "EQUIPMENT_NOT_FOUND");
            var hidden = send(http, "GET", machine, rabatToken, null);
            assertThat(hidden.body().replace(id, unknownId)).isEqualTo(unknown.body());
            var hiddenUpdate = send(http, "PUT", machine, rabatToken, update);
            assertThat(hiddenUpdate.body().replace(id, unknownId))
                    .isEqualTo(
                            send(http, "PUT", machines + "/" + unknownId, rabatToken, update)
                                    .body()
                                    .replace(id, unknownId));
            assertProblem(hiddenUpdate, 404, "EQUIPMENT_NOT_FOUND");
            var foreignLine =
                    send(
                            http,
                            "POST",
                            machines,
                            rabatToken,
                            PUMP.formatted(casablancaLine).replace("pmp-01", "OTHER-01"));
            assertProblem(foreignLine, 404, "LINE_NOT_FOUND");
            assertThat(foreignLine.body())
                    .isEqualTo(
                            send(
                                            http,
                                            "POST",
                                            machines,
                                            rabatToken,
                                            PUMP.formatted(UUID.randomUUID())
                                                    .replace("pmp-01", "OTHER-01"))
                                    .body());
            assertThat(send(http, "GET", machines, rabatToken, null).body()).isEqualTo("[]");
            assertThat(count(jdbc)).isEqualTo(1);

            // Assignments are read on every request, so a removal applies to the open session.
            unassign(jdbc, manager, casablanca);
            assertThat(send(http, "GET", machine, token, null).body()).isEqualTo(hidden.body());
            assertThat(send(http, "GET", machines, token, null).body()).isEqualTo("[]");
            assertProblem(send(http, "PUT", machine, token, update), 404, "EQUIPMENT_NOT_FOUND");
            assign(jdbc, manager, casablanca);

            // A change that meets an uncommitted site removal waits for it, then is refused.
            assertProblem(
                    sendDuringSiteRemoval(
                            jdbc,
                            manager,
                            casablanca,
                            () ->
                                    send(
                                            http,
                                            "POST",
                                            machines,
                                            token,
                                            PUMP.formatted(casablancaLine)
                                                    .replace("pmp-01", "NEW-01"))),
                    404,
                    "LINE_NOT_FOUND");
            assign(jdbc, manager, casablanca);
            assertProblem(
                    sendDuringSiteRemoval(
                            jdbc,
                            manager,
                            casablanca,
                            () -> send(http, "PUT", machine, token, update)),
                    404,
                    "EQUIPMENT_NOT_FOUND");
            assertThat(count(jdbc)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT version FROM siyana.equipment", Integer.class))
                    .isZero();

            // The refusals come from the site scope: the other manager creates on their own line.
            assertThat(
                            send(
                                            http,
                                            "POST",
                                            machines,
                                            rabatToken,
                                            PUMP.formatted(rabatLine).replace("pmp-01", "RAB-01"))
                                    .statusCode())
                    .isEqualTo(201);
        });
    }

    @Test
    void EQ02_machineListFiltersBySiteAndLineWithinTheCallersSites() throws Exception {
        run((jdbc, http, api) -> {
            UUID casablanca = site(jdbc, "CAS");
            UUID rabat = site(jdbc, "RAB");
            UUID tangier = site(jdbc, "TNG");
            UUID first = line(jdbc, casablanca, "CAS-L1");
            UUID second = line(jdbc, casablanca, "CAS-L2");
            UUID rabatLine = line(jdbc, rabat, "RAB-L1");
            UUID tangierLine = line(jdbc, tangier, "TNG-L1");
            UUID manager = account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            assign(jdbc, manager, casablanca);
            assign(jdbc, manager, rabat);
            assign(jdbc, manager, tangier);
            String token = login(http, api, "manager@example.invalid");
            String machines = api + "machines";
            for (var machine :
                    List.of(
                            Map.entry("c-2", first),
                            Map.entry("C-1", first),
                            Map.entry("C-3", second),
                            Map.entry("R-1", rabatLine),
                            Map.entry("T-1", tangierLine))) {
                assertThat(
                                send(
                                                http,
                                                "POST",
                                                machines,
                                                token,
                                                PUMP.formatted(machine.getValue())
                                                        .replace(" pmp-01 ", machine.getKey()))
                                        .statusCode())
                        .isEqualTo(201);
            }
            unassign(jdbc, manager, tangier);

            assertThat(codes(http, machines, token)).containsExactly("C-1", "c-2", "C-3", "R-1");
            assertThat(codes(http, machines + "?siteId=" + casablanca, token))
                    .containsExactly("C-1", "c-2", "C-3");
            assertThat(codes(http, machines + "?lineId=" + first, token))
                    .containsExactly("C-1", "c-2");
            assertThat(codes(http, machines + "?siteId=" + casablanca + "&lineId=" + second, token))
                    .containsExactly("C-3");
            // A line of another site, or a site or line outside the caller's sites, matches
            // nothing.
            assertThat(codes(http, machines + "?siteId=" + rabat + "&lineId=" + first, token))
                    .isEmpty();
            assertThat(codes(http, machines + "?siteId=" + tangier, token)).isEmpty();
            assertThat(codes(http, machines + "?lineId=" + tangierLine, token)).isEmpty();
            assertThat(codes(http, machines + "?siteId=" + UUID.randomUUID(), token)).isEmpty();
            for (String query : List.of("?siteId=x", "?lineId=" + first + "0", "?siteId=")) {
                assertProblem(
                        send(http, "GET", machines + query, token, null), 400, "INVALID_REQUEST");
            }
        });
    }

    @Test
    void EQ01_migrationFillsTheRecordOfExistingMachines() throws Exception {
        String base = "jdbc:postgresql://127.0.0.1:54329/";
        String database = "machine_migration_" + UUID.randomUUID().toString().replace("-", "");
        var server =
                new JdbcTemplate(
                        new DriverManagerDataSource(base + "postgres", "siyana", "siyana-test"));
        server.execute("CREATE DATABASE " + database);
        var dataSource = new DriverManagerDataSource(base + database, "siyana", "siyana-test");
        try {
            Flyway.configure()
                    .dataSource(dataSource)
                    .defaultSchema("public")
                    .target("9")
                    .load()
                    .migrate();
            var jdbc = new JdbcTemplate(dataSource);
            UUID technician = UUID.fromString("23000000-0000-4000-8000-000000000001");
            UUID site = site(jdbc, "G2");
            UUID line = UUID.randomUUID();
            jdbc.update(
                    "INSERT INTO siyana.production_lines (id, site_id, code, name) VALUES (?, ?, ?, ?)",
                    line,
                    site,
                    "G2-L1",
                    "Ligne fictive G2");
            UUID named = UUID.fromString("23000000-0000-4000-8000-000000000003");
            UUID unnamed = UUID.fromString("0a1b2c3d-0000-4000-8000-00000000000f");
            for (UUID machine : List.of(named, unnamed)) {
                jdbc.update(
                        "INSERT INTO siyana.equipment (id, site_id, line_id) VALUES (?, ?, ?)",
                        machine,
                        site,
                        line);
            }
            jdbc.update(
                    "INSERT INTO siyana.users (id, email, password_hash) VALUES (?, ?, 'x')",
                    technician,
                    "technicien.g2@example.invalid");
            for (String name : List.of("Ventilateur fictif", " Pompe fictive G2 ")) {
                UUID order = UUID.randomUUID();
                jdbc.update(
                        """
                        INSERT INTO siyana.work_orders
                            (id, site_id, equipment_id, kind, priority, due_at, created_by, created_at)
                        VALUES (?, ?, ?, 'CORRECTIVE', 'NORMAL', now(), ?, now())
                        """,
                        order,
                        site,
                        named,
                        technician);
                jdbc.update(
                        """
                        INSERT INTO siyana.sync_work_order (id, account_id, equipment_id, equipment_name)
                        VALUES (?, ?, ?, ?)
                        """,
                        order,
                        technician,
                        named,
                        name);
            }

            Flyway.configure().dataSource(dataSource).defaultSchema("public").load().migrate();

            var rows =
                    jdbc.queryForList(
                            """
                            SELECT code, name, model, serial_number, criticality, state, location,
                                   version
                            FROM siyana.equipment ORDER BY code
                            """);
            var expected = new HashMap<String, Object>();
            expected.put("code", "0A1B2C3D00004000800000000000000F");
            expected.put("name", expected.get("code"));
            expected.put("model", null);
            expected.put("serial_number", null);
            expected.put("criticality", "MEDIUM");
            expected.put("state", "IN_SERVICE");
            expected.put("location", "Ligne fictive G2");
            expected.put("version", 0L);
            var pilot = new HashMap<>(expected);
            pilot.put("code", "23000000000040008000000000000003");
            pilot.put("name", "Pompe fictive G2");
            assertThat(rows).containsExactly(expected, pilot);
        } finally {
            server.execute("DROP DATABASE IF EXISTS " + database + " WITH (FORCE)");
        }
    }

    private static Map<String, Object> record(
            String id,
            UUID site,
            UUID line,
            String code,
            String name,
            String model,
            String serialNumber,
            String criticality,
            String state,
            String location,
            int version) {
        var record = new HashMap<String, Object>();
        record.put("id", id);
        record.put("siteId", site.toString());
        record.put("lineId", line.toString());
        record.put("code", code);
        record.put("name", name);
        record.put("model", model);
        record.put("serialNumber", serialNumber);
        record.put("criticality", criticality);
        record.put("state", state);
        record.put("location", location);
        record.put("version", version);
        return record;
    }

    private static Map<String, Object> record(String json) {
        return JsonPath.read(json, "$");
    }

    // Escapes control characters, so the server sees them rather than unreadable JSON.
    private static String json(Map<String, Object> body) {
        return JsonMapper.builder().build().writeValueAsString(body);
    }

    private static List<String> codes(HttpClient http, String url, String token) throws Exception {
        var response = send(http, "GET", url, token, null);
        assertThat(response.statusCode()).isEqualTo(200);
        return JsonPath.read(response.body(), "$[*].code");
    }

    private static int count(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT count(*) FROM siyana.equipment", Integer.class);
    }
}
