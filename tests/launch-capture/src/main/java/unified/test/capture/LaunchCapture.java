package unified.test.capture;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * AT4.1: records how Gradle launched this JVM and stops it before the game starts. The agent argument is the output
 * file. Its own {@code -javaagent} option is left out of the recorded arguments.
 */
public final class LaunchCapture {
    private LaunchCapture() {
    }

    public static void premain(String output) {
        int status = 0;
        try {
            ProcessHandle.Info info = ProcessHandle.current().info();
            List<String> command = new ArrayList<>();
            command.add(info.command().orElseThrow());
            for (String argument : info.arguments().orElseThrow()) {
                if (!argument.startsWith("-javaagent:") || !argument.contains("launch-capture")) {
                    command.add(argument);
                }
            }
            StringBuilder json = new StringBuilder("{\n  \"command\": [");
            for (int i = 0; i < command.size(); i++) {
                json.append(i == 0 ? "" : ", ").append(quote(command.get(i)));
            }
            json.append("],\n  \"cwd\": ").append(quote(System.getProperty("user.dir"))).append(",\n  \"env\": {");
            boolean first = true;
            for (Map.Entry<String, String> entry : new TreeMap<>(System.getenv()).entrySet()) {
                json.append(first ? "\n    " : ",\n    ").append(quote(entry.getKey())).append(": ")
                    .append(quote(entry.getValue()));
                first = false;
            }
            json.append("\n  }\n}\n");
            Path file = Path.of(output);
            Files.createDirectories(file.getParent());
            Files.writeString(file, json, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            System.err.println("[launch-capture] failed: " + e);
            status = 1;
        }
        Runtime.getRuntime().halt(status);
    }

    private static String quote(String value) {
        StringBuilder out = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.append('"').toString();
    }
}
