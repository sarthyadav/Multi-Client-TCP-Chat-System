
import java.io.*;
import java.net.*;

/**
 * Step 1: basic client. Connects to the server, lets me type messages from
 * stdin, sends them, and prints whatever comes back.
 *
 * Still single-threaded and blocking - I'll only be able to send a message
 * and read the response in strict turns for now. That's fine for Step 1.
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
            System.out.println("Connected to server. Type a message ('/quit' to exit).");

            String userInput;
            while ((userInput = stdIn.readLine()) != null) {
                out.println(userInput);

                if (userInput.equalsIgnoreCase("/quit")) {
                    System.out.println(in.readLine());
                    break;
                }

                String response = in.readLine();
                System.out.println(response);
            }

        } catch (UnknownHostException e) {
            System.err.println("Could not resolve host: " + SERVER_ADDRESS);
        } catch (IOException e) {
            System.err.println("Connection failed: " + e.getMessage());
        }
    }
}
