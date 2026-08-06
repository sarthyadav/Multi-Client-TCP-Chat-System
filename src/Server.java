import java.io.*;
import java.net.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.logging.Logger;

/**
 * Step 5: two robustness changes from Step 4.
 *
 * 1. Thread creation is now bounded - a fixed-size ExecutorService instead
 *    of raw `new Thread()` per client. Past MAX_THREADS, new client tasks
 *    queue up waiting for a free thread instead of the JVM spawning
 *    unlimited OS threads (which is how you accidentally DoS your own
 *    server, or get DoS'd by someone opening a flood of connections).
 *
 * 2. A hard connection cap (MAX_CLIENTS) - once we're at capacity, new
 *    connections get a polite rejection message and are closed immediately
 *    instead of sitting in the executor's queue indefinitely.
 */
public class Server {

    private static final int PORT = 5000;
    private static final int MAX_THREADS = 50;   // pool size
    private static final int MAX_CLIENTS = 100;  // hard cap, separate from pool size

    private static final List<ClientHandler> clients = new CopyOnWriteArrayList<>();
    private static final Logger logger = ServerLogger.get();

    public static void main(String[] args) {
        ServerLogger.init();
        logger.info("Starting server on port " + PORT + "...");

        // Fixed pool - bounded, unlike Executors.newCachedThreadPool()
        // which would just recreate the unbounded-threads problem we're
        // trying to fix here.
        ExecutorService pool = Executors.newFixedThreadPool(MAX_THREADS);

        try (ServerSocket serverSocket = new ServerSocket(PORT)) {

            logger.info("Waiting for clients to connect...");

            while (true) {
                Socket clientSocket = serverSocket.accept();

                if (clients.size() >= MAX_CLIENTS) {
                    rejectClient(clientSocket);
                    continue;
                }

                logger.info("Client connected: " + clientSocket.getInetAddress());

                ClientHandler handler = new ClientHandler(clientSocket, clients);
                clients.add(handler);
                pool.execute(handler);
            }

        } catch (IOException e) {
            logger.severe("Server failed to start: " + e.getMessage());
        } finally {
            pool.shutdown();
        }
    }

    // Server is full - tell the connecting client why, then close. Better
    // than silently dropping them or letting them queue forever.
    private static void rejectClient(Socket clientSocket) {
        try (PrintWriter out = new PrintWriter(clientSocket.getOutputStream(), true)) {
            out.println("Server is full. Please try again later.");
            logger.warning("Rejected connection from " + clientSocket.getInetAddress()
                    + " - server at capacity (" + MAX_CLIENTS + ")");
        } catch (IOException e) {
            logger.warning("Error rejecting client: " + e.getMessage());
        } finally {
            try {
                clientSocket.close();
            } catch (IOException e) {
                logger.warning("Error closing rejected client socket: " + e.getMessage());
            }
        }
    }
}