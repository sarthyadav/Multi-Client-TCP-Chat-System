import java.io.*;
import java.net.*;

/**
 * Step 2: one instance of this = one connected client, running on its own
 * thread. This used to just be a private method on Server (handleClient),
 * but I pulled it out into its own class because Step 3 needs it to know
 * about the shared list of clients (to broadcast), and Step 4 needs it to
 * clean itself up on disconnect - both need somewhere to live.
 *
 * Implements Runnable (not extends Thread) on purpose - I don't need any
 * Thread-specific behavior, and this way ClientHandler could theoretically
 * be reused with something other than a raw Thread later (executor, etc).
 */
public class ClientHandler implements Runnable {

    private final Socket clientSocket;

    public ClientHandler(Socket clientSocket) {
        this.clientSocket = clientSocket;
    }

    @Override
    public void run() {
        try (
                BufferedReader in = new BufferedReader(
                        new InputStreamReader(clientSocket.getInputStream()));
                PrintWriter out = new PrintWriter(clientSocket.getOutputStream(), true)
        ) {
            String line;
            while ((line = in.readLine()) != null) {
                System.out.println("[" + clientSocket.getInetAddress() + "] " + line);

                if (line.equalsIgnoreCase("/quit")) {
                    out.println("Goodbye.");
                    break;
                }

                out.println("Echo: " + line);
            }

        } catch (IOException e) {
            System.err.println("Connection error with " + clientSocket.getInetAddress()
                    + ": " + e.getMessage());
        } finally {
            try {
                clientSocket.close();
                System.out.println("Closed connection: " + clientSocket.getInetAddress());
            } catch (IOException e) {
                System.err.println("Error closing socket: " + e.getMessage());
            }
        }
    }
}