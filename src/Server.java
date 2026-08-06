import java.io.*;
import java.net.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

/**
 * Step 5 (revised): added friendly client naming. Raw IP:port in every log
 * line and chat message was unreadable once messages started flowing -
 * "Client-1", "Client-2" etc is what an actual chat app would show, and
 * it's a lot easier to follow in logs too.
 */
public class Server {

    private static final int PORT = 5000;
    private static final int MAX_THREADS = 50;
    private static final int MAX_CLIENTS = 100;

    private static final List<ClientHandler> clients = new CopyOnWriteArrayList<>();
    private static final Logger logger = ServerLogger.get();

    // Simple incrementing counter for friendly names. AtomicInteger because
    // multiple client-connect events could theoretically race on this if
    // accept() ever returns faster than we can finish handing off - using
    // getAndIncrement() keeps the increment itself atomic.
    private static final AtomicInteger clientCounter = new AtomicInteger(1);

    public static void main(String[] args) {
        ServerLogger.init();
        logger.info("Starting server on port " + PORT + "...");

        ExecutorService pool = Executors.newFixedThreadPool(MAX_THREADS);

        try (ServerSocket serverSocket = new ServerSocket(PORT)) {

            logger.info("Waiting for clients to connect...");

            while (true) {
                Socket clientSocket = serverSocket.accept();

                if (clients.size() >= MAX_CLIENTS) {
                    rejectClient(clientSocket);
                    continue;
                }

                String displayName = "Client-" + clientCounter.getAndIncrement();
                logger.info(displayName + " connected from " + clientSocket.getInetAddress());

                ClientHandler handler = new ClientHandler(clientSocket, clients, displayName);
                clients.add(handler);
                pool.execute(handler);
            }

        } catch (IOException e) {
            logger.severe("Server failed to start: " + e.getMessage());
        } finally {
            pool.shutdown();
        }
    }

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