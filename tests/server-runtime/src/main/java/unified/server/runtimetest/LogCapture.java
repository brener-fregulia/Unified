package unified.server.runtimetest;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/** AT3: the companion's own log lines (audit, warnings) as the server logged them, for in-process servers. */
final class LogCapture extends AbstractAppender {
    private static final List<String> LINES = new CopyOnWriteArrayList<>();
    private static boolean installed;

    private LogCapture() {
        super("UnifiedAcceptanceCapture", null, null, true, Property.EMPTY_ARRAY);
    }

    static synchronized void install() {
        if (installed) {
            return;
        }
        installed = true;
        LoggerContext context = (LoggerContext) LogManager.getContext(false);
        LogCapture appender = new LogCapture();
        appender.start();
        context.getConfiguration().getRootLogger().addAppender(appender, null, null);
        context.updateLoggers();
    }

    @Override
    public void append(LogEvent event) {
        if (event.getLoggerName().startsWith("unified_server")) {
            LINES.add(event.getLevel() + " " + event.getMessage().getFormattedMessage());
        }
    }

    static List<String> lines() {
        return List.copyOf(LINES);
    }

    static void clear() {
        LINES.clear();
    }
}
