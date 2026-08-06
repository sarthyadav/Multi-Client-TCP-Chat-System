# Multi-Client TCP Chat System

A chat server built from raw Java sockets — no frameworks. Built to actually
understand what's happening at the OS/networking level (thread lifecycle,
synchronization, connection handling) instead of relying on something like
Spring or Netty to hide it.

A server accepts multiple simultaneous client connections and broadcasts
messages between them in real time, handling clients joining/leaving
cleanly and avoiding race conditions when multiple clients read/write at
once.

## Tech stack

- Core Java (JDK 21)
- `java.net` — raw TCP sockets, no framework
- `java.util.concurrent` — thread pool, synchronization primitives
- `java.util.logging` — structured logging, no external library

## Architecture

**Thread-per-client model.** The server's main thread does exactly one
thing in a loop: call `accept()`, and the moment a client connects, hand
that socket off to a thread from a bounded pool and immediately go back to
`accept()` for the next one. Each connected client gets its own
`ClientHandler` running independently, blocked on reading from its own
socket - one client waiting for input never stops the server from
accepting or serving anyone else.

```
Server (main thread)
  └── loop: accept() → hand off to ExecutorService (max 50 threads)
              │
              ├── ClientHandler (Client-1) — own thread, own socket
              ├── ClientHandler (Client-2) — own thread, own socket
              └── ClientHandler (Client-N) — own thread, own socket

All ClientHandlers share one CopyOnWriteArrayList<ClientHandler>,
used to broadcast messages to everyone else connected.
```

### Why thread-per-client instead of NIO/selectors

NIO (`Selector`, non-blocking channels) is what real high-throughput
servers use, since it lets one thread manage thousands of connections via
an event loop instead of one thread per connection. But NIO hides most of
the actual threading/synchronization behavior behind an event-driven
abstraction — and the whole point of this project was to demonstrate
understanding of that behavior directly. Thread-per-client is also
genuinely fine up to a few hundred/thousand connections, which is far past
what a chat demo needs. Documenting this trade-off explicitly, since it's
the first thing I'd expect to get asked about in an interview.

### Concurrency design

Two separate synchronization problems, solved two different ways:

**1. The shared client list.** Every `ClientHandler` needs to read the
list of all connected clients to broadcast messages, while new
connections are concurrently being added and disconnecting clients are
being removed. A plain `ArrayList` isn't safe here — concurrent
modification during iteration can throw `ConcurrentModificationException`
or silently corrupt internal state. Using `CopyOnWriteArrayList` instead:
reads (broadcasting) vastly outnumber writes (joins/leaves) in a chat
app, which is exactly the access pattern this collection is built for.
Iteration always works off a stable snapshot, so a broadcast loop is safe
even while another thread is adding a new client mid-iteration.

**2. Writing to one client's socket.** If two different sender threads try
to broadcast to the *same* recipient at the same instant, their writes
could interleave mid-message on that recipient's `PrintWriter`. Each
`ClientHandler.sendMessage()` is `synchronized`, so only one thread can
write to a given client's stream at a time.

### Resource limits

Naive thread-per-client (`new Thread()` per connection, no limit) is a
real resource-exhaustion vector — someone opens enough connections and you
exhaust server memory/OS thread limits. Fixed with:
- A bounded `ExecutorService` (`newFixedThreadPool`) instead of raw
  threads — past the pool size, connections queue instead of spawning
  unlimited OS threads.
- A hard connection cap, independent of the pool size — once at capacity,
  new connections get a polite rejection message instead of queuing
  indefinitely.
- A max message length per line, since `readLine()` will happily buffer
  an unbounded amount of data from a client sending one giant line with no
  newline.

### Disconnect handling

Cleanup on disconnect (removing from the client list, notifying others,
closing the socket) is split into independently-guarded steps, not one
try block. If notifying other clients about a leave throws (e.g. because
another client's socket is also already dead), that shouldn't prevent
*this* client's socket from actually getting closed — a naive single
try/catch would leak the socket in that scenario. Also distinguishes a
graceful `/quit` from an abrupt drop (closed terminal, network failure) in
both logs and the message shown to other clients.

## A real concurrency bug I found while load testing

Wrote a load test harness (`LoadTest.java`) that spins up 15 simulated
clients concurrently and verifies every message reaches every other
client with zero loss or duplication. First run: **763 out of 1050**
expected messages arrived — a real bug, not a fluke.

**Root cause:** the test was treating "client's socket successfully
connected" as "client is ready." But a TCP handshake can complete via the
OS's connection backlog *before* the server's `accept()` loop has
actually processed that connection and registered it in the shared
client list. So some clients started sending messages before a few
slower-to-register clients were actually subscribed to receive them —
messages silently missed.

**Fix:** instead of signaling "ready" at the transport layer (socket
connected), the test now waits for an application-layer acknowledgment —
the server's own "Welcome" message, which only gets sent after the
`ClientHandler` is confirmed running and already added to the broadcast
list. That's a real guarantee instead of an assumption. After the fix:
**1050/1050**, consistently.

## Running it

Requires JDK 21+.

```bash
# compile everything
cd src
javac *.java

# start the server (leave running)
java Server

# in a separate terminal, run as many clients as you want
java Client
```

Type `/quit` in a client to leave gracefully; closing the terminal
directly simulates an abrupt disconnect (both are handled and logged
differently).

### Load testing

With the server running:

```bash
java LoadTest
```

Spins up 15 concurrent simulated clients, has them all send messages at
the same instant, and reports whether every message was received exactly
once by every other client.

## Possible next steps

- Swap the line-delimited protocol for explicit message framing
  (length-prefixed messages), which would make multi-line paste handling
  and large messages fully robust instead of relying on buffering
  heuristics.
- NIO/selector-based version, to compare against this thread-per-client
  implementation directly.
- Persistent message history / chat rooms.
- Basic auth instead of anonymous auto-assigned client names.
