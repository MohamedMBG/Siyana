import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

class WebOpenApi {
    private static final List<String> OPERATIONS =
            List.of("login", "refreshSession", "logout", "changePassword", "listEquipment");

    private record Operation(String path, String method, String status, Map<?, ?> contract) {}

    public static void main(String[] args) throws Exception {
        var yaml = new Yaml(new SafeConstructor(new LoaderOptions()));
        var api = map(yaml.load(Files.readString(Path.of("docs/openapi-v0.yml"))));
        var auth = map(yaml.load(Files.readString(Path.of("docs/openapi/auth.yml"))));
        var authPaths = map(auth.get("paths"));
        var operations = new HashMap<String, Operation>();

        for (var route : map(api.get("paths")).entrySet()) {
            var path = (String) route.getKey();
            var item = map(route.getValue());
            if (item.get("$ref") instanceof String ref) {
                var prefix = "./openapi/auth.yml#/paths/";
                if (!ref.startsWith(prefix)) {
                    continue;
                }
                var refPath = ref.substring(prefix.length()).replace("~1", "/").replace("~0", "~");
                item = map(authPaths.get(refPath));
            }
            for (var method : List.of("get", "post")) {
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
                                    path, method.toUpperCase(Locale.ROOT), statuses.getFirst(), operation);
                    if (operations.put(name, routeContract) != null) {
                        throw new IllegalArgumentException("Duplicate operation " + name);
                    }
                }
            }
        }
        var generated =
                new StringBuilder("// Derived from docs/openapi-v0.yml and docs/openapi/auth.yml.\n")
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
        var parameters = map(map(auth.get("components")).get("parameters"));
        var client = map(parameters.get("Client"));
        if (!"header".equals(client.get("in"))
                || !(client.get("name") instanceof String header)
                || !list(map(client.get("schema")).get("enum")).contains("web")) {
            throw new IllegalArgumentException("Expected a web client header");
        }
        generated.append("} as const;\n\n")
                .append("export const webClientHeader = { '%s': 'web' } as const;\n".formatted(header));
        var login = operations.get("login");
        appendType(
                generated,
                "Credentials",
                jsonSchema(auth, map(login.contract().get("requestBody"))));
        var loginTokens = responseSchema(auth, login);
        if (!loginTokens.equals(responseSchema(auth, operations.get("refreshSession")))) {
            throw new IllegalArgumentException("Expected the same token schema for login and refresh");
        }
        appendType(generated, "Tokens", loginTokens);
        appendType(
                generated,
                "PasswordChange",
                jsonSchema(auth, map(operations.get("changePassword").contract().get("requestBody"))));
        var equipment = responseSchema(api, operations.get("listEquipment"));
        if (!"array".equals(equipment.get("type"))) {
            throw new IllegalArgumentException("Expected an equipment array");
        }
        appendType(generated, "Equipment", component(api, map(equipment.get("items"))));
        Files.writeString(Path.of("backoffice/src/shared/openapi.ts"), generated);
    }

    private static Map<?, ?> responseSchema(Map<?, ?> document, Operation operation) {
        var responses = map(operation.contract().get("responses"));
        return jsonSchema(document, map(responses.get(operation.status())));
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

    // shortcut: emit the pilot's string and boolean fields, use a full generator for richer schemas.
    private static void appendType(StringBuilder output, String name, Map<?, ?> schema) {
        var required = list(schema.get("required"));
        output.append("\nexport type %s = {\n".formatted(name));
        for (var property : map(schema.get("properties")).entrySet()) {
            var type = map(property.getValue()).get("type");
            if (!"string".equals(type) && !"boolean".equals(type)) {
                throw new IllegalArgumentException(
                        "Expected a string or boolean field in " + name + ": " + property.getKey());
            }
            var optional = required.contains(property.getKey()) ? "" : "?";
            output.append("  %s%s: %s;\n".formatted(property.getKey(), optional, type));
        }
        output.append("};\n");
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
