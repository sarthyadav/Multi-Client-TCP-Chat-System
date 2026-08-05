import java.io.*;
import java.net.*;
import java.util.List;

/**
 * Step 4: cleanup is now resilient to partial failure. Previously, if
 * broadcasting the "left the chat" message threw (say, because another
 * client's socket was already dead), the socket.close() right after it
 * would never run - a leaked socket. Now each cleanup action is wrapped
 * independently so one failing doesn't skip the others.
 *
 * Also tracking WHY a client disconnected (graceful /quit vs abrupt drop)
 * for clearer logging - useful when debugging which one actually happened.
 */
public class ClientHandler implements Runnable {

    private final Socket clientSocket;
    private final List<ClientHandler> clients;
    private PrintWriter out;
    private String clientLabel;

    // Tracks whether the client asked to leave, vs the connection just
    // dying underneath us. Set right before we break out of the read loop.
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

            System.out.println(clientLabel + " joined.");
            broadcast(clientLabel + " has joined the chat.", this);

            String line;
            while ((line = in.readLine()) != null) {
                System.out.println("[" + clientLabel + "] " + line);

                if (line.equalsIgnoreCase("/quit")) {
                    quitGracefully = true;
                    sendMessage("Goodbye.");
                    break;
                }

                broadcast(clientLabel + ": " + line, this);
            }
            // If readLine() returned null instead of us breaking on /quit,
            // that means the client closed the connection without saying
            // goodbye (closed terminal, network drop, etc) - quitGracefully
            // stays false, and we'll log that distinction below.

        } catch (IOException e) {
            // This is the "connection actively broke while we were using
            // it" case - different from a clean null return above. Both are
            // realistic ways to lose a client, not necessarily bugs.
            System.err.println(safeLabel() + " connection error: " + e.getMessage());
        } finally {
            cleanup();
        }
    }

    /**
     * Cleanup with each step isolated - if one throws, the rest still run.
     * Order matters: remove from the shared list FIRST so no other thread
     * can try to broadcast to a socket we're about to close.
     */
    private void cleanup() {
        clients.remove(this);

        try {
            String reason = quitGracefully ? "left the chat" : "disconnected unexpectedly";
            broadcast(safeLabel() + " has " + reason + ".", this);
        } catch (Exception e) {
            System.err.println("Failed to broadcast disconnect notice for "
                    + safeLabel() + ": " + e.getMessage());
        }

        try {
            clientSocket.close();
            System.out.println(safeLabel() + " connection closed ("
                    + (quitGracefully ? "graceful quit" : "dropped") + ").");
        } catch (IOException e) {
            System.err.println("Error closing socket for " + safeLabel()
                    + ": " + e.getMessage());
        }
    }

    // clientLabel might still be null if the client disconnected before we
    // finished the handshake in run() - fall back to something readable
    // instead of printing "null" in logs.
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