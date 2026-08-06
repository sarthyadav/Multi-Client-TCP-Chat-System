import java.io.*;
import java.net.*;
import java.util.List;
import java.util.logging.Logger;

/**
 * Step 5 (revised): every log line and broadcast now uses the friendly
 * displayName (e.g. "Client-1") instead of raw IP:port. The address is
 * still logged once at connect time in Server, for anyone who actually
 * needs it for debugging - it's just not repeated on every single line
 * anymore.
 */
public class ClientHandler implements Runnable {

    private static final int MAX_MESSAGE_LENGTH = 2000;

    private final Socket clientSocket;
    private final List<ClientHandler> clients;
    private final Logger logger = ServerLogger.get();
    private final String displayName;
    private PrintWriter out;
    private volatile boolean quitGracefully = false;

    public ClientHandler(Socket clientSocket, List<ClientHandler> clients, String displayName) {
        this.clientSocket = clientSocket;
        this.clients = clients;
        this.displayName = displayName;
    }

    @Override
    public void run() {
        try (
                BufferedReader in = new BufferedReader(
                        new InputStreamReader(clientSocket.getInputStream()))
        ) {
            out = new PrintWriter(clientSocket.getOutputStream(), true);

            sendMessage("Welcome! You are " + displayName + ".");
            logger.info(displayName + " joined.");
            broadcast(displayName + " has joined the chat.", this);

            String line;
            while ((line = in.readLine()) != null) {

                if (line.length() > MAX_MESSAGE_LENGTH) {
                    logger.warning(displayName + " sent an oversized message ("
                            + line.length() + " chars) - disconnecting.");
                    sendMessage("Message too long. Disconnecting.");
                    break;
                }

                if (line.equalsIgnoreCase("/quit")) {
                    quitGracefully = true;
                    sendMessage("Goodbye.");
                    break;
                }

                // Log a condensed single-line version - if this was a
                // coalesced multi-line paste, "\n" markers become " | " so
                // one chat message stays one log entry instead of sprawling
                // across the log file.
                String logSafeLine = line.replace("\\n", " | ");
                logger.info(displayName + ": " + logSafeLine);
                logger.info(""); // blank spacer - makes it easier to tell where one message ends and the next begins

                broadcast(displayName + ": " + line, this);
            }

        } catch (IOException e) {
            logger.warning(displayName + " connection error: " + e.getMessage());
        } finally {
            cleanup();
        }
    }

    private void cleanup() {
        clients.remove(this);

        try {
            String reason = quitGracefully ? "left the chat" : "disconnected unexpectedly";
            broadcast(displayName + " has " + reason + ".", this);
        } catch (Exception e) {
            logger.warning("Failed to broadcast disconnect notice for "
                    + displayName + ": " + e.getMessage());
        }

        try {
            clientSocket.close();
            logger.info(displayName + " connection closed ("
                    + (quitGracefully ? "graceful quit" : "dropped") + ").");
        } catch (IOException e) {
            logger.warning("Error closing socket for " + displayName + ": " + e.getMessage());
        }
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