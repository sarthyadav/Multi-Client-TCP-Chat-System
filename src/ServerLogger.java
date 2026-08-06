import java.io.IOException;
import java.util.logging.*;

/**
 * Step 5: centralized logging setup so Server and ClientHandler both log
 * through the same configuration instead of each rolling their own. Logs
 * to console AND a file (chat-server.log) - the file is gitignored since
 * logs are runtime output, not source.
 *
 * Using java.util.logging since it's built into the JDK - no external
 * framework needed for a project this size, and it's still "real" logging
 * (levels, timestamps) instead of raw println.
 */
public class ServerLogger {

    private static final Logger LOGGER = Logger.getLogger("ChatServer");
    private static boolean initialized = false;

    // Call this once at startup before anyone logs anything.
    public static synchronized void init() {
        if (initialized) return;

        LOGGER.setUseParentHandlers(false); // avoid duplicate console output

        // Simple one-line-per-entry format instead of java.util.logging's
        // default two-line format - easier to actually read.
        SimpleFormatter formatter = new SimpleFormatter() {
            @Override
            public String format(LogRecord record) {
                // Empty-message log calls are used as spacers between chat
                // messages - print just a blank line, not a timestamped
                // line with nothing in it.
                if (record.getMessage().isEmpty()) {
                    return String.format("%n");
                }
                return String.format("[%1$tF %1$tT] [%2$s] %3$s%n",
                        record.getMillis(), record.getLevel(), record.getMessage());
            }
        };

        ConsoleHandler consoleHandler = new ConsoleHandler();
        consoleHandler.setFormatter(formatter);
        LOGGER.addHandler(consoleHandler);

        try {
            FileHandler fileHandler = new FileHandler("chat-server.log", true); // append mode
            fileHandler.setFormatter(formatter);
            LOGGER.addHandler(fileHandler);
        } catch (IOException e) {
            // Not fatal - server can run with console-only logging if the
            // log file can't be created (e.g. permissions issue).
            LOGGER.warning("Could not create log file, continuing with console logging only: "
                    + e.getMessage());
        }

        initialized = true;
    }

    public static Logger get() {
        return LOGGER;
    }
}