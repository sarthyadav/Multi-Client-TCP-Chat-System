import java.io.*;
import java.net.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Step 6: load test harness. NOT part of the actual chat system - this is
 * a throwaway tool I run manually to prove the server holds up under real
 * concurrent load, instead of just eyeballing 2-3 manually opened clients.
 *
 * Spins up NUM_CLIENTS simulated clients on their own threads, each
 * connecting for real over a socket. A CountDownLatch holds them all at
 * the starting line until every single one has connected, THEN releases
 * them to send messages at (as close as Java can get to) the same instant -
 * that's the actual stress test of the synchronized broadcast logic.
 *
 * Correctness check: with N clients each sending M messages, every message
 * should reach exactly N-1 recipients (everyone except the sender). Total
 * expected receives across the whole test = N * M * (N - 1). If the actual
 * count doesn't match, something is getting lost or duplicated under load.
 */
public class LoadTest {

    private static final String SERVER_ADDRESS = "localhost";
    private static final int SERVER_PORT = 5000;
    private static final int NUM_CLIENTS = 15;
    private static final int MESSAGES_PER_CLIENT = 5;

    // Total chat messages actually received across ALL simulated clients -
    // AtomicInteger because every client's listener thread increments this
    // concurrently.
    private static final AtomicInteger totalReceived = new AtomicInteger(0);

    public static void main(String[] args) throws InterruptedException {
        System.out.println("Starting load test: " + NUM_CLIENTS + " clients, "
                + MESSAGES_PER_CLIENT + " messages each.");

        CountDownLatch allConnected = new CountDownLatch(NUM_CLIENTS);
        CountDownLatch allDone = new CountDownLatch(NUM_CLIENTS);
        ExecutorService pool = Executors.newFixedThreadPool(NUM_CLIENTS);

        for (int i = 0; i < NUM_CLIENTS; i++) {
            int clientId = i;
            pool.submit(() -> runVirtualClient(clientId, allConnected, allDone));
        }

        // Wait for the whole test to finish (generous timeout in case
        // something hangs, so the test doesn't run forever).
        boolean finished = allDone.await(30, TimeUnit.SECONDS);
        pool.shutdown();

        int expected = NUM_CLIENTS * MESSAGES_PER_CLIENT * (NUM_CLIENTS - 1);
        int actual = totalReceived.get();

        System.out.println();
        System.out.println("=== Load Test Results ===");
        System.out.println("Clients:            " + NUM_CLIENTS);
        System.out.println("Messages per client: " + MESSAGES_PER_CLIENT);
        System.out.println("Expected receives:   " + expected);
        System.out.println("Actual receives:     " + actual);
        System.out.println("Finished in time:    " + finished);

        if (actual == expected && finished) {
            System.out.println("RESULT: PASS - no messages lost or duplicated.");
        } else {
            System.out.println("RESULT: FAIL - mismatch indicates lost/duplicated messages.");
        }
    }

    private static void runVirtualClient(int id, CountDownLatch allConnected, CountDownLatch allDone) {
        try (
                Socket socket = new Socket(SERVER_ADDRESS, SERVER_PORT);
                BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                PrintWriter out = new PrintWriter(socket.getOutputStream(), true)
        ) {
            // Listener thread - counts every actual chat message received,
            // and signals "I'm truly registered" only once the server's
            // welcome message arrives. That's the real proof this client's
            // ClientHandler is running and already in the shared clients
            // list - the TCP handshake completing on its own does NOT
            // guarantee that (the OS backlog can accept a connection before
            // the server's accept() loop has gotten to it).
            Thread listener = new Thread(() -> {
                try {
                    String line;
                    while ((line = in.readLine()) != null) {
                        if (line.startsWith("Welcome!")) {
                            allConnected.countDown();
                        } else if (line.matches("^Client-\\d+: load-test-msg.*")) {
                            totalReceived.incrementAndGet();
                        }
                    }
                } catch (IOException ignored) {
                    // Expected once we close the socket at the end of the test.
                }
            });
            listener.start();

            // Wait until EVERY client has confirmed real registration
            // (not just TCP-connected) before anyone starts sending.
            allConnected.await();

            for (int m = 0; m < MESSAGES_PER_CLIENT; m++) {
                out.println("load-test-msg-" + id + "-" + m);
            }

            // Give broadcasts a moment to actually arrive before we
            // disconnect and stop counting.
            Thread.sleep(2000);

            out.println("/quit");

        } catch (IOException | InterruptedException e) {
            System.err.println("Virtual client " + id + " failed: " + e.getMessage());
        } finally {
            allDone.countDown();
        }
    }
}