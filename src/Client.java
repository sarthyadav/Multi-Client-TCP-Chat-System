import java.io.*;
import java.net.*;
import java.util.Scanner;

/**
 * Step 3: client needs a rework here. Before, it was strict request/response
 * - send a line, read exactly one line back. That breaks now that the
 * server can push messages to me at ANY time (someone else's chat message,
 * a join/leave notice) - not just right after I send something.
 *
 * Fix: split into two threads.
 *   - main thread: reads my keyboard input, sends it.
 *   - a second thread: continuously reads from the socket and prints
 *     whatever arrives, whenever it arrives.
 * These run independently so incoming broadcasts don't have to wait for me
 * to type something first.
 */
public class Client {

    private static final String SERVER_ADDRESS = "localhost";
    private static final int SERVER_PORT = 5000;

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

            // Listener thread - just prints whatever the server sends, in a
            // loop, forever (until the connection closes). This is what
            // lets broadcasts show up without me having to type anything.
            Thread listenerThread = new Thread(() -> {
                try {
                    String serverMessage;
                    while ((serverMessage = in.readLine()) != null) {
                        System.out.println(serverMessage);
                    }
                } catch (IOException e) {
                    System.out.println("Disconnected from server.");
                }
            });
            listenerThread.start();

            // Main thread stays focused on reading my input and sending it.
            String userInput;
            while ((userInput = stdIn.readLine()) != null) {
                out.println(userInput);
                if (userInput.equalsIgnoreCase("/quit")) {
                    break;
                }
            }

        } catch (UnknownHostException e) {
            System.err.println("Could not resolve host: " + SERVER_ADDRESS);
        } catch (IOException e) {
            System.err.println("Connection failed: " + e.getMessage());
        }
    }
}
