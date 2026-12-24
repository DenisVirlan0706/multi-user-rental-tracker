package infrastructure;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/** Shared log format. Callers pass IDs and fixed error codes, never input or exception messages. */
public final class AppLogger {
    private static final String LOG_PATH_ENV = "RENTAL_LOG_PATH";

    private static final AppLogger SHARED =
            new AppLogger(Clock.systemUTC(), outputFor(System.getenv(LOG_PATH_ENV)));

    private final Clock clock;
    private final Consumer<String> output;

    public AppLogger(Clock clock, Consumer<String> output) {
        this.clock = clock;
        this.output = output;
    }

    public static AppLogger get() {
        return SHARED;
    }
    static Consumer<String> outputFor(String logPath) {
        if (logPath == null || logPath.isBlank()) {
            return line -> System.err.println(line);
        }
        Path file = Path.of(logPath).toAbsolutePath();
        return line -> {
            System.err.println(line);
            try {
                Files.createDirectories(file.getParent());
                Files.writeString(file, line + System.lineSeparator(), StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                System.err.println("Could not write to the log file");
            }
        };
    }
    public void info(String event, Map<String, ?> context) {
        write("INFO", event, context);
    }

    public void warn(String event, Map<String, ?> context) {
        write("WARN", event, context);
    }

    public void error(String event, Map<String, ?> context) {
        write("ERROR", event, context);
    }

    private void write(String level, String event, Map<String, ?> context) {
        StringBuilder line = new StringBuilder()
                .append(Instant.now(clock)).append(" | ")
                .append(String.format(Locale.ROOT, "%-5s", level)).append(" | ")
                .append(token(event)).append(" | ");
        context.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            String key = entry.getKey();
            String value = String.valueOf(entry.getValue());
            boolean sensitive = key.toLowerCase(Locale.ROOT)
                    .matches(".*(password|passphrase|credential|secret|token|hash).*")
                    || value.matches("(?s).*\\$2[aby]\\$\\d{2}\\$.*");
            line.append(token(key)).append('=')
                    .append(sensitive ? "[REDACTED]" : token(value)).append(' ');
        });
        output.accept(line.toString().stripTrailing());
    }

    private static String token(String value) {
        return value.replaceAll("[\\s|=]", "_");
    }
}
