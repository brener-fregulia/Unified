package unified.qol.core.era;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import java.io.IOException;
import java.io.Reader;

/** JSON exactly as RFC 8259 writes it, by Minecraft's Gson (version adapter). */
public final class StrictReader {
    private StrictReader() {
    }

    public static JsonReader of(Reader text) throws IOException {
        JsonReader reader = new JsonReader(text);
        reader.setStrictness(Strictness.STRICT);
        return reader;
    }

    /** The next value of a reader from {@link #of}. */
    public static JsonElement parse(JsonReader reader) throws IOException {
        return JsonParser.parseReader(reader);
    }
}
