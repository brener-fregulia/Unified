package unified.qol.core.era;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.MalformedJsonException;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.io.StringWriter;

/**
 * JSON exactly as RFC 8259 writes it. 1.21.3's Gson (2.10.1) has no strict mode: its reader, when not lenient, still
 * takes literals in any case, control characters in strings and two more escapes. Those are refused here first.
 */
public final class StrictReader {
    private static final TypeAdapter<JsonElement> ELEMENTS = new Gson().getAdapter(JsonElement.class);

    private StrictReader() {
    }

    public static JsonReader of(Reader text) throws IOException {
        StringWriter copy = new StringWriter();
        text.transferTo(copy);
        String json = copy.toString();
        refuseLeniencies(json);
        return new JsonReader(new StringReader(json));
    }

    /** The next value of a reader from {@link #of}; {@code JsonParser} would make the reader lenient. */
    public static JsonElement parse(JsonReader reader) throws IOException {
        return ELEMENTS.read(reader);
    }

    private static void refuseLeniencies(String json) throws IOException {
        boolean string = false;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (string) {
                if (c < ' ') {
                    throw new MalformedJsonException("control character in a string at " + i);
                }
                if (c == '\\') {
                    i++;
                    if (i < json.length() && (json.charAt(i) == '\'' || json.charAt(i) == '\n')) {
                        throw new MalformedJsonException("invalid escape at " + i);
                    }
                } else if (c == '"') {
                    string = false;
                }
            } else if (c == '"') {
                string = true;
            } else if (c >= 'A' && c <= 'Z' && c != 'E') { // an exponent is the only capital outside strings
                throw new MalformedJsonException("invalid literal at " + i);
            } else if (c == 'E' && (i == 0 || !Character.isDigit(json.charAt(i - 1)))) {
                throw new MalformedJsonException("invalid literal at " + i);
            }
        }
    }
}
