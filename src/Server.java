import java.io.*;
import java.net.*;

/**
 * Step 2: multi-client server.
 *
 * Big change from Step 1 - main() no longer talks to a client directly.
 * Its ONLY job now is to sit in a loop calling accept(), and the instant a
 * client connects, spin up a new thread for them and go straight back to
 * accept() for the next one. This is what lets multiple clients be
 * connected at the same time - each has its own thread doing its own
 * blocking reads, so one client waiting on input doesn't stop the server
 * from accepting someone else.
 */
public class Server {

    private static final int PORT = 5000;

    public static void main(String[] args) {
        System.out.println("Starting server on port " + PORT + "...");

        try (ServerSocket serverSocket = new ServerSocket(PORT)) {

            System.out.println("Waiting for clients to connect...");

            while (true) {
                Socket clientSocket = serverSocket.accept();
                System.out.println("Client connected: " + clientSocket.getInetAddress());

                ClientHandler handler = new ClientHandler(clientSocket);
                Thread clientThread = new Thread(handler);
                clientThread.start();
            }

        } catch (IOException e) {
            System.err.println("Server failed to start: " + e.getMessage());
        }
    }
}