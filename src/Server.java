import java.io.*;
import java.net.*;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Step 3: server now owns the shared list of connected clients, so handlers
 * can broadcast to each other. Using CopyOnWriteArrayList instead of a plain
 * ArrayList - broadcasts (reads/iteration) happen constantly, joins/leaves
 * (writes) are comparatively rare, which is exactly the access pattern this
 * collection is built for. Every add/remove copies the backing array, but
 * iteration never has to worry about another thread mutating the list
 * underneath it mid-loop.
 */
public class Server {

    private static final int PORT = 5000;

    // CopyOnWriteArrayList is thread-safe on its own - I don't need to wrap
    // access to this list in synchronized blocks myself.
    private static final List<ClientHandler> clients = new CopyOnWriteArrayList<>();

    public static void main(String[] args) {
        System.out.println("Starting server on port " + PORT + "...");

        try (ServerSocket serverSocket = new ServerSocket(PORT)) {

            System.out.println("Waiting for clients to connect...");

            while (true) {
                Socket clientSocket = serverSocket.accept();
                System.out.println("Client connected: " + clientSocket.getInetAddress());

                ClientHandler handler = new ClientHandler(clientSocket, clients);
                clients.add(handler);

                Thread clientThread = new Thread(handler);
                clientThread.start();
            }

        } catch (IOException e) {
            System.err.println("Server failed to start: " + e.getMessage());
        }
    }
}