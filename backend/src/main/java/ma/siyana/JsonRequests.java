package ma.siyana;

import java.util.UUID;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Strict request parsing; {@link Invalid} is answered with 400 INVALID_REQUEST. */
public final class JsonRequests {
    private static final JsonMapper STRICT_JSON =
            JsonMapper.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();

    private JsonRequests() {}

    public static final class Invalid extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    /** Accepts only the canonical form: {@link UUID#fromString} also accepts shortened groups. */
    public static UUID uuid(String text) {
        try {
            UUID id = UUID.fromString(text);
            if (id.toString().equalsIgnoreCase(text)) return id;
        } catch (IllegalArgumentException invalid) {
            throw new Invalid();
        }
        throw new Invalid();
    }

    /** Parses a JSON object and refuses duplicate keys. */
    public static JsonNode object(String json) {
        if (json == null) {
            throw new Invalid();
        }
        JsonNode body;
        try {
            body = STRICT_JSON.readTree(json);
        } catch (JacksonException invalid) {
            throw new Invalid();
        }
        if (!body.isObject()) {
            throw new Invalid();
        }
        return body;
    }
}
