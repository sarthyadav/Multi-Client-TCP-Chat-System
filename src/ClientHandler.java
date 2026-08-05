import java.io.*;
import java.net.*;
import java.util.List;

/**
 * Step 3: now holds a reference to the shared client list so it can
 * broadcast to everyone else. Two synchronization concerns here:
 *
 * 1. Iterating `clients` to broadcast - safe without extra locking because
 *    it's a CopyOnWriteArrayList (see Server.java for why).
 *
 * 2. Writing to THIS handler's own PrintWriter - this is NOT automatically
 *    safe. Two different sender threads could both try to broadcast to me
 *    at the same instant, both calling my sendMessage() concurrently. If I
 *    don't guard the actual write, their bytes can interleave mid-message
 *    on the wire. That's what the synchronized keyword on sendMessage() is
 *    for - only one thread can be inside that method for a given
 *    ClientHandler instance at a time.
 */
public class ClientHandler implements Runnable {

    private final Socket clientSocket;
    private final List<ClientHandler> clients;
    private PrintWriter out;
    private String clientLabel;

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
            // out is a field now (not a local try-with-resources var) since
            // other threads need to reach it via sendMessage() to broadcast.
            out = new PrintWriter(clientSocket.getOutputStream(), true);
            clientLabel = clientSocket.getInetAddress() + ":" + clientSocket.getPort();

            System.out.println(clientLabel + " joined.");
            broadcast(clientLabel + " has joined the chat.", this);

            String line;
            while ((line = in.readLine()) != null) {
                System.out.println("[" + clientLabel + "] " + line);

                if (line.equalsIgnoreCase("/quit")) {
                    sendMessage("Goodbye.");
                    break;
                }

                // Broadcast to everyone EXCEPT the sender - excludeSelf
                // param stops you seeing your own message echoed back.
                broadcast(clientLabel + ": " + line, this);
            }

        } catch (IOException e) {
            System.err.println("Connection error with " + clientSocket.getInetAddress()
                    + ": " + e.getMessage());
        } finally {
            // Basic cleanup for now - Step 4 handles this more carefully
            // (e.g. distinguishing graceful vs dropped connections).
            clients.remove(this);
            broadcast(clientLabel + " has left the chat.", this);
            try {
                clientSocket.close();
                System.out.println("Closed connection: " + clientLabel);
            } catch (IOException e) {
                System.err.println("Error closing socket: " + e.getMessage());
            }
        }
    }

    /**
     * Sends a message to just this client. synchronized so two threads
     * broadcasting to the same recipient at once can't interleave their
     * writes on this PrintWriter.
     */
    public synchronized void sendMessage(String message) {
        out.println(message);
    }

    /**
     * Sends a message to every connected client except the one passed in
     * (usually the sender, so they don't see their own message echoed).
     */
    private void broadcast(String message, ClientHandler excludeSelf) {
        for (ClientHandler client : clients) {
            if (client != excludeSelf) {
                client.sendMessage(message);
            }
        }
    }
}