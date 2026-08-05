import java.io.*;
import java.net.*;

/**
 * Step 1: single-client server.
 *
 * This is intentionally the dumbest possible version - one server, one client,
 * no threading. Just proving I understand the raw socket lifecycle before I
 * add concurrency on top of it in Step 2.
 *
 * Flow: bind -> accept (blocks until someone connects) -> read/write -> close.
 */
public class Server {

    private static final int PORT = 5000;

    public static void main(String[] args) {
        System.out.println("Starting server on port " + PORT + "...");

        try (ServerSocket serverSocket = new ServerSocket(PORT)) {

            System.out.println("Waiting for a client to connect...");

            Socket clientSocket = serverSocket.accept();
            System.out.println("Client connected: " + clientSocket.getInetAddress());

            handleClient(clientSocket);

        } catch (IOException e) {
            System.err.println("Server failed to start or crashed: " + e.getMessage());
        }
    }

    private static void handleClient(Socket clientSocket) {
        try (
                BufferedReader in = new BufferedReader(
                        new InputStreamReader(clientSocket.getInputStream()));
                PrintWriter out = new PrintWriter(clientSocket.getOutputStream(), true)
        ) {
            String line;
            while ((line = in.readLine()) != null) {
                System.out.println("Received: " + line);

                if (line.equalsIgnoreCase("/quit")) {
                    out.println("Goodbye.");
                    break;
                }

                out.println("Echo: " + line);
            }

        } catch (IOException e) {
            System.err.println("Connection error: " + e.getMessage());
        } finally {
            try {
                clientSocket.close();
                System.out.println("Client disconnected, socket closed.");
            } catch (IOException e) {
                System.err.println("Error closing socket: " + e.getMessage());
            }
        }
    }
}