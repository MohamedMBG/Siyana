import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

class WebOpenApi {
    private static final List<String> OPERATIONS =
            List.of(
                    "login",
                    "refreshSession",
                    "logout",
                    "changePassword",
                    "listMachines",
                    "submitInterventionRequest",
                    "listMyInterventionRequests",
                    "listInterventionRequests",
                    "acceptInterventionRequest",
                    "rejectInterventionRequest",
                    "listFailureEpisodes",
                    "listWorkOrders",
                    "createWorkOrder",
                    "getWorkOrder",
                    "listAssignableTechnicians",
                    "assignWorkOrder",
                    "transitionWorkOrder",
                    "listPreventivePlans",
                    "createPreventivePlan",
                    "getPreventivePlan",
                    "editPreventivePlan",
                    "deactivatePreventivePlan");

    private static final Pattern PATH_REFERENCE = Pattern.compile("\\./openapi/([a-z-]+\\.yml)#/paths/(.+)");

    private static final Yaml YAML = new Yaml(new SafeConstructor(new LoaderOptions()));

    // The document holds the components that the operation's local references point to.
    private record Operation(
            String path, String method, String status, Map<?, ?> contract, Map<?, ?> document) {}

    public static void main(String[] args) throws Exception {
        var api = load("docs/openapi-v0.yml");
        var documents = new HashMap<String, Map<?, ?>>();
        var operations = new HashMap<String, Operation>();

        for (var route : map(api.get("paths")).entrySet()) {
            var path = (String) route.getKey();
            var item = map(route.getValue());
            var document = api;
            if (item.get("$ref") instanceof String ref) {
                var reference = PATH_REFERENCE.matcher(ref);
                if (!reference.matches()) {
                    throw new IllegalArgumentException("Expected a path of docs/openapi: " + ref);
                }
                document = documents.get(reference.group(1));
                if (document == null) {
                    document = load("docs/openapi/" + reference.group(1));
                    documents.put(reference.group(1), document);
                }
                var refPath = reference.group(2).replace("~1", "/").replace("~0", "~");
                item = map(map(document.get("paths")).get(refPath));
            }
            for (var method : List.of("get", "post", "put")) {
                if (item.get(method) instanceof Map<?, ?> operation
                        && operation.get("operationId") instanceof String name
                        && OPERATIONS.contains(name)) {
                    var statuses =
                            map(operation.get("responses")).keySet().stream()
                                    .map(Object::toString)
                                    .filter(status -> status.matches("2[0-9]{2}"))
                                    .toList();
                    if (statuses.size() != 1) {
                        throw new IllegalArgumentException("Expected one success status for " + name);
                    }
                    var routeContract =
                            new Operation(
                                    path,
                                    method.toUpperCase(Locale.ROOT),
                                    statuses.getFirst(),
                                    operation,
                                    document);
                    if (operations.put(name, routeContract) != null) {
                        throw new IllegalArgumentException("Duplicate operation " + name);
                    }
                }
            }
        }
        var generated =
                new StringBuilder("// Derived from docs/openapi-v0.yml and the files it references.\n")
                        .append("export const operations = {\n");
        for (var name : OPERATIONS) {
            var operation = operations.get(name);
            if (operation == null) {
                throw new IllegalArgumentException("Missing operation " + name);
            }
            generated.append(
                    "  %s: { method: '%s', path: '%s', status: %s },\n"
                            .formatted(name, operation.method(), operation.path(), operation.status()));
        }
        var login = operations.get("login");
        var auth = login.document();
        var parameters = map(map(auth.get("components")).get("parameters"));
        var client = map(parameters.get("Client"));
        if (!"header".equals(client.get("in"))
                || !(client.get("name") instanceof String header)
                || !list(map(client.get("schema")).get("enum")).contains("web")) {
            throw new IllegalArgumentException("Expected a web client header");
        }
        generated.append("} as const;\n\n")
                .append("export const webClientHeader = { '%s': 'web' } as const;\n".formatted(header));
        var enums = new HashMap<String, List<?>>();
        appendType(generated, enums, auth, "Credentials", requestSchema(login));
        var loginTokens = responseSchema(login);
        if (!loginTokens.equals(responseSchema(operations.get("refreshSession")))) {
            throw new IllegalArgumentException("Expected the same token schema for login and refresh");
        }
        appendType(generated, enums, auth, "Tokens", loginTokens);
        var changePassword = operations.get("changePassword");
        appendType(generated, enums, auth, "PasswordChange", requestSchema(changePassword));

        var machines = operations.get("listMachines");
        var summary =
                list(arrayItems(machines).get("oneOf")).stream()
                        .map(WebOpenApi::map)
                        .filter(item -> "#/components/schemas/MachineSummary".equals(item.get("$ref")))
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("Expected the minimal machine read"));
        appendType(
                generated, enums, machines.document(), "MachineSummary", component(machines.document(), summary));

        var submit = operations.get("submitInterventionRequest");
        var requests = submit.document();
        appendType(generated, enums, requests, "InterventionRequestInput", requestSchema(submit));
        var request = responseSchema(submit);
        if (!request.equals(arrayItems(operations.get("listMyInterventionRequests")))) {
            throw new IllegalArgumentException("Expected the same request schema for submission and list");
        }
        appendType(generated, enums, requests, "InterventionRequest", request);
        var accept = operations.get("acceptInterventionRequest");
        var reject = operations.get("rejectInterventionRequest");
        if (!request.equals(arrayItems(operations.get("listInterventionRequests")))
                || !request.equals(responseSchema(accept)) || !request.equals(responseSchema(reject))) {
            throw new IllegalArgumentException("Expected the same intervention request response schemas");
        }
        appendType(generated, enums, requests, "RequestDecision", requestSchema(reject));
        appendType(generated, enums, requests, "AcceptRequestDecision", requestSchema(accept));
        var episodePage = map(responseSchema(operations.get("listFailureEpisodes")).get("properties"));
        appendType(generated, enums, requests, "FailureEpisode",
                component(requests, map(map(episodePage.get("items")).get("items"))));
        var create = operations.get("createWorkOrder");
        var assign = operations.get("assignWorkOrder");
        var orders = create.document();
        var order = responseSchema(create);
        var transition = operations.get("transitionWorkOrder");
        if (!order.equals(arrayItems(operations.get("listWorkOrders"))) || !order.equals(responseSchema(assign))
                || !order.equals(responseSchema(operations.get("getWorkOrder")))
                || !order.equals(responseSchema(transition))) {
            throw new IllegalArgumentException("Expected the same work order schema");
        }
        appendType(generated, enums, orders, "WorkOrderInput", requestSchema(create));
        appendType(generated, enums, orders, "WorkOrder", order);
        appendType(generated, enums, orders, "Technician", arrayItems(operations.get("listAssignableTechnicians")));
        appendType(generated, enums, orders, "AssignmentInput", requestSchema(assign));
        appendType(generated, enums, orders, "TransitionInput", requestSchema(transition));

        var createPlan = operations.get("createPreventivePlan");
        var editPlan = operations.get("editPreventivePlan");
        var plans = createPlan.document();
        var plan = responseSchema(createPlan);
        if (!plan.equals(responseSchema(operations.get("getPreventivePlan")))
                || !plan.equals(responseSchema(editPlan))
                || !plan.equals(responseSchema(operations.get("deactivatePreventivePlan")))) {
            throw new IllegalArgumentException("Expected the same preventive plan schema");
        }
        var planPage = map(responseSchema(operations.get("listPreventivePlans")).get("properties"));
        appendType(generated, enums, plans, "PlanInput", requestSchema(createPlan));
        appendType(generated, enums, plans, "PlanEdit", requestSchema(editPlan));
        appendType(generated, enums, plans, "PlanSummary", component(plans, map(map(planPage.get("items")).get("items"))));
        appendType(generated, enums, plans, "PlanDetail", plan);
        Files.writeString(Path.of("backoffice/src/shared/openapi.ts"), generated);
    }

    private static Map<?, ?> load(String file) throws IOException {
        return map(YAML.load(Files.readString(Path.of(file))));
    }

    private static Map<?, ?> requestSchema(Operation operation) {
        return jsonSchema(operation.document(), map(operation.contract().get("requestBody")));
    }

    private static Map<?, ?> responseSchema(Operation operation) {
        var responses = map(operation.contract().get("responses"));
        return jsonSchema(operation.document(), map(responses.get(operation.status())));
    }

    private static Map<?, ?> arrayItems(Operation operation) {
        var array = responseSchema(operation);
        if (!"array".equals(array.get("type"))) {
            throw new IllegalArgumentException("Expected an array response");
        }
        return component(operation.document(), map(array.get("items")));
    }

    private static Map<?, ?> jsonSchema(Map<?, ?> document, Map<?, ?> payload) {
        var media = map(map(component(document, payload).get("content")).get("application/json"));
        return component(document, map(media.get("schema")));
    }

    private static Map<?, ?> component(Map<?, ?> document, Map<?, ?> value) {
        if (value.get("$ref") instanceof String ref) {
            var parts = ref.split("/", 4);
            if (parts.length != 4 || !"#".equals(parts[0]) || !"components".equals(parts[1])) {
                throw new IllegalArgumentException("Expected a local component reference: " + ref);
            }
            return map(map(map(document.get("components")).get(parts[2])).get(parts[3]));
        }
        return value;
    }

    // shortcut: emit string, boolean, integer, string array and named string enum fields; use a full generator for richer schemas.
    private static void appendType(
            StringBuilder output, Map<String, List<?>> enums, Map<?, ?> document, String name, Map<?, ?> schema) {
        var parts =
                schema.get("allOf") instanceof List<?> all
                        ? all.stream().map(part -> component(document, map(part))).toList()
                        : List.of(schema);
        var fields = new StringBuilder();
        for (var part : parts) {
            appendFields(output, fields, enums, document, name, part);
        }
        output.append("\nexport type %s = {\n%s};\n".formatted(name, fields));
    }

    private static void appendFields(
            StringBuilder output,
            StringBuilder fields,
            Map<String, List<?>> enums,
            Map<?, ?> document,
            String name,
            Map<?, ?> schema) {
        var required = list(schema.get("required"));
        for (var property : map(schema.get("properties")).entrySet()) {
            var value = map(property.getValue());
            var definition = component(document, value);
            String type;
            if (definition.get("enum") instanceof List<?> values
                    && value.get("$ref") instanceof String ref
                    && "string".equals(definition.get("type"))) {
                type = ref.substring(ref.lastIndexOf('/') + 1);
                var emitted = enums.putIfAbsent(type, values);
                if (emitted != null && !emitted.equals(values)) {
                    throw new IllegalArgumentException("Two enums named " + type);
                }
                if (emitted == null) {
                    output.append(
                            "\nexport const %s = [%s] as const;\nexport type %s = (typeof %s)[number];\n"
                                    .formatted(
                                            type,
                                            values.stream()
                                                    .map(item -> "'" + item + "'")
                                                    .collect(Collectors.joining(", ")),
                                            type,
                                            type));
                }
            } else if (definition.get("type") instanceof String scalar
                    && List.of("string", "boolean", "integer").contains(scalar)
                    && !definition.containsKey("enum")) {
                type = "integer".equals(scalar) ? "number" : scalar;
            } else if ("array".equals(definition.get("type"))
                    && "string".equals(map(definition.get("items")).get("type"))) {
                type = "string[]";
            } else {
                throw new IllegalArgumentException(
                        "Unsupported field in " + name + ": " + property.getKey());
            }
            var nullable = Boolean.TRUE.equals(value.get("nullable")) ? " | null" : "";
            var optional = required.contains(property.getKey()) ? "" : "?";
            fields.append("  %s%s: %s%s;\n".formatted(property.getKey(), optional, type, nullable));
        }
    }

    private static Map<?, ?> map(Object value) {
        if (value instanceof Map<?, ?> map) {
            return map;
        }
        throw new IllegalArgumentException("Expected an OpenAPI object");
    }

    private static List<?> list(Object value) {
        if (value instanceof List<?> list) {
            return list;
        }
        throw new IllegalArgumentException("Expected an OpenAPI array");
    }
}
