package ma.siyana;

import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import java.util.regex.Pattern;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Strict request parsing; {@link Invalid} is answered with 400 INVALID_REQUEST. */
public final class JsonRequests {
    private static final JsonMapper STRICT_JSON =
            JsonMapper.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();
    private static final Pattern UTC_INSTANT =
            Pattern.compile(
                    "[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]{1,6})?Z");

    private JsonRequests() {}

    public static final class Invalid extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    /** Accepts only the canonical form: {@link UUID#fromString} also accepts shortened groups. */
    public static UUID uuid(String text) {
        if (text == null) {
            throw new Invalid();
        }
        try {
            UUID id = UUID.fromString(text);
            if (id.toString().equalsIgnoreCase(text)) return id;
        } catch (IllegalArgumentException invalid) {
            throw new Invalid();
        }
        throw new Invalid();
    }

    /**
     * Accepts only a UTC instant with the Z suffix and at most six fractional digits, so PostgreSQL
     * stores it without loss.
     */
    public static OffsetDateTime instant(String text) {
        if (text != null && UTC_INSTANT.matcher(text).matches()) {
            try {
                return OffsetDateTime.parse(text);
            } catch (DateTimeParseException invalid) {
                throw new Invalid();
            }
        }
        throw new Invalid();
    }

    /**
     * Returns the string stripped of surrounding white space. Refuses another JSON type, an empty
     * value, a control character, a lone surrogate (which PostgreSQL cannot store) and more than
     * {@code maxLength} characters (code points).
     */
    public static String text(JsonNode node, int maxLength) {
        String value = node.stringValue(null);
        if (value == null) {
            throw new Invalid();
        }
        value = value.strip();
        int length = value.codePointCount(0, value.length());
        if (length == 0
                || length > maxLength
                || value.codePoints()
                        .anyMatch(cp ->
                                Character.isISOControl(cp)
                                        || Character.getType(cp) == Character.SURROGATE)) {
            throw new Invalid();
        }
        return value;
    }

    /** Accepts only the exact name of a constant. */
    public static <E extends Enum<E>> E choice(Class<E> type, JsonNode node) {
        String name = node.stringValue(null);
        if (name != null) {
            for (E constant : type.getEnumConstants()) {
                if (constant.name().equals(name)) return constant;
            }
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
