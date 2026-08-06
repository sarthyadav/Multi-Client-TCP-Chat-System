import java.io.*;
import java.net.*;

/**
 * Step 5 (revised): two additions.
 *
 * 1. Paste coalescing - if I paste a multi-line block, all those lines land
 *    in stdin's buffer at once. Checking System.in.available() after each
 *    readLine() lets me tell "is there more of THIS paste waiting" vs "the
 *    user is done typing" - so a pasted paragraph goes out as ONE message
 *    instead of one message per line. Joined with a literal "\n" marker
 *    (not an actual newline - has to stay one line since the wire protocol
 *    is still line-delimited) and unescaped back to real line breaks when
 *    displaying on the receiving end.
 *
 * 2. Color-coded senders - ANSI escape codes, color picked by hashing the
 *    sender's name so it's consistent for the whole session without the
 *    server needing to know anything about colors.
 */
public class Client {

    private static final String SERVER_ADDRESS = "localhost";
    private static final int SERVER_PORT = 5000;

    private static final String[] COLORS = {
            "\u001B[36m", // cyan
            "\u001B[32m", // green
            "\u001B[33m", // yellow
            "\u001B[35m", // magenta
            "\u001B[34m", // blue
            "\u001B[31m", // red
    };
    private static final String RESET = "\u001B[0m";

    public static void main(String[] args) {
        try (
                Socket socket = new Socket(SERVER_ADDRESS, SERVER_PORT);
                BufferedReader in = new BufferedReader(
                        new InputStreamReader(socket.getInputStream()));
                PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
                BufferedReader stdIn = new BufferedReader(
                        new InputStreamReader(System.in))
        ) {
            System.out.println("Connected. Type a message ('/quit' to exit).");

            Thread listenerThread = new Thread(() -> {
                try {
                    String serverMessage;
                    while ((serverMessage = in.readLine()) != null) {
                        System.out.println(colorize(unescape(serverMessage)));
                        System.out.println(); // spacer - matches the server log format, easier to tell messages apart
                    }
                } catch (IOException e) {
                    System.out.println("Disconnected from server.");
                }
            });
            listenerThread.start();

            String firstLine;
            while ((firstLine = stdIn.readLine()) != null) {

                if (firstLine.equalsIgnoreCase("/quit")) {
                    out.println(firstLine);
                    break;
                }

                // Grab any additional lines already buffered from the same
                // paste, instead of sending one message per line.
                StringBuilder combined = new StringBuilder(firstLine);
                while (System.in.available() > 0) {
                    String nextLine = stdIn.readLine();
                    if (nextLine == null) break;
                    combined.append("\\n").append(nextLine);
                }

                out.println(combined.toString());
            }

        } catch (UnknownHostException e) {
            System.err.println("Could not resolve host: " + SERVER_ADDRESS);
        } catch (IOException e) {
            System.err.println("Connection failed: " + e.getMessage());
        }
    }

    // Turns the escaped "\n" markers back into real line breaks for display.
    private static String unescape(String message) {
        return message.replace("\\n", System.lineSeparator());
    }

    // Colors the sender's name prefix consistently based on a hash of the
    // name - same client always gets the same color for the session.
    private static String colorize(String message) {
        int colonIndex = message.indexOf(": ");
        if (colonIndex > 0) {
            String name = message.substring(0, colonIndex);
            if (name.matches("Client-\\d+")) {
                String color = COLORS[Math.abs(name.hashCode()) % COLORS.length];
                return color + message + RESET;
            }
        }
        return message;
    }
}