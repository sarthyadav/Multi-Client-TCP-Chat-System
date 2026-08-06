import java.io.*;
import java.net.*;
import java.util.List;
import java.util.logging.Logger;

/**
 * Step 5: switched all System.out/err calls to the shared logger, and added
 * a max message length check - readLine() will happily buffer an
 * unbounded amount of data if a client sends a huge line with no newline,
 * which is a cheap way to eat server memory. We cap it and disconnect
 * anyone who violates it rather than trusting client input blindly.
 */
public class ClientHandler implements Runnable {

    private static final int MAX_MESSAGE_LENGTH = 2000;

    private final Socket clientSocket;
    private final List<ClientHandler> clients;
    private final Logger logger = ServerLogger.get();
    private PrintWriter out;
    private String clientLabel;
    private volatile boolean quitGracefully = false;

    public ClientHandler(Socket clientSocket, List<ClientHandler> clients) {
        this.clientSocket = clientSocket;
        this.clients = clients;
    }

    @Override
    public void run() {
        try (
                BufferedReader in = new BufferedReader(
                        new InputStreamReader(clientSocket.getInputStream()))
        ) {
            out = new PrintWriter(clientSocket.getOutputStream(), true);
            clientLabel = clientSocket.getInetAddress() + ":" + clientSocket.getPort();

            logger.info(clientLabel + " joined.");
            broadcast(clientLabel + " has joined the chat.", this);

            String line;
            while ((line = in.readLine()) != null) {

                if (line.length() > MAX_MESSAGE_LENGTH) {
                    logger.warning(clientLabel + " sent an oversized message ("
                            + line.length() + " chars) - disconnecting.");
                    sendMessage("Message too long. Disconnecting.");
                    break;
                }

                logger.info("[" + clientLabel + "] " + line);

                if (line.equalsIgnoreCase("/quit")) {
                    quitGracefully = true;
                    sendMessage("Goodbye.");
                    break;
                }

                broadcast(clientLabel + ": " + line, this);
            }

        } catch (IOException e) {
            logger.warning(safeLabel() + " connection error: " + e.getMessage());
        } finally {
            cleanup();
        }
    }

    private void cleanup() {
        clients.remove(this);

        try {
            String reason = quitGracefully ? "left the chat" : "disconnected unexpectedly";
            broadcast(safeLabel() + " has " + reason + ".", this);
        } catch (Exception e) {
            logger.warning("Failed to broadcast disconnect notice for "
                    + safeLabel() + ": " + e.getMessage());
        }

        try {
            clientSocket.close();
            logger.info(safeLabel() + " connection closed ("
                    + (quitGracefully ? "graceful quit" : "dropped") + ").");
        } catch (IOException e) {
            logger.warning("Error closing socket for " + safeLabel() + ": " + e.getMessage());
        }
    }

    private String safeLabel() {
        return clientLabel != null ? clientLabel : clientSocket.getInetAddress().toString();
    }

    public synchronized void sendMessage(String message) {
        out.println(message);
    }

    private void broadcast(String message, ClientHandler excludeSelf) {
        for (ClientHandler client : clients) {
            if (client != excludeSelf) {
                client.sendMessage(message);
            }
        }
    }
}