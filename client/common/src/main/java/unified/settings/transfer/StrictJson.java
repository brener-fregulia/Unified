package unified.settings.transfer;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import org.jspecify.annotations.Nullable;

/** Strict reading of untrusted JSON: valid UTF-8, one object, nothing after it (Gson bounds the nesting itself). */
final class StrictJson {
    private StrictJson() {
    }

    /** The object, or null for anything else. */
    static @Nullable JsonObject object(byte[] bytes) {
        try (JsonReader reader = new JsonReader(new StringReader(
                StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()))) {
            reader.setStrictness(Strictness.STRICT);
            JsonElement element = JsonParser.parseReader(reader);
            return element.isJsonObject() && reader.peek() == JsonToken.END_DOCUMENT ? element.getAsJsonObject() : null;
        } catch (IOException | JsonParseException | IllegalStateException e) {
            return null;
        }
    }

    /** A whole number of at least 1, or null. */
    static @Nullable Integer positive(@Nullable JsonElement element) {
        if (element instanceof JsonPrimitive p && p.isNumber()) {
            try {
                int value = new BigDecimal(p.getAsString()).intValueExact();
                return value >= 1 ? value : null;
            } catch (ArithmeticException | NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    static @Nullable String string(@Nullable JsonElement element) {
        return element instanceof JsonPrimitive p && p.isString() ? p.getAsString() : null;
    }

    /** The document's schema; a file without one is schema 1, as its owners read it. Null when it is not a number. */
    static @Nullable Integer schema(JsonObject document) {
        return document.has("schemaVersion") ? positive(document.get("schemaVersion")) : Integer.valueOf(1);
    }
}
