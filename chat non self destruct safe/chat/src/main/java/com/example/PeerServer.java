package com.example;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public class PeerServer implements Runnable {

    private final int port;
    private final PeerNode node;
    private volatile boolean running;
    private ServerSocket serverSocket;

    public PeerServer(int port, PeerNode node) {
        this.port = port;
        this.node = node;
    }

    public void start() {
        running = true;
        Thread thread = new Thread(this, "peer-server-" + port);
        thread.setDaemon(false);
        thread.start();
    }

    public void run() {
        try (ServerSocket openedSocket = new ServerSocket(port)) {
            serverSocket = openedSocket;
            System.out.println("Peer server listening on port " + port);

            while (running) {
                Socket socket = openedSocket.accept();
                Thread thread = new Thread(() -> handleConnection(socket), "peer-connection-handler");
                thread.setDaemon(true);
                thread.start();
            }

        } catch (Exception e) {
            System.out.println("Peer server stopped: " + e.getMessage());
        }
    }

    public void stop() {
        running = false;

        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (Exception e) {
            // Server socket may already be closed.
        }
    }

    private void handleConnection(Socket socket) {
        try (Socket closeableSocket = socket;
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(closeableSocket.getInputStream(), StandardCharsets.UTF_8));
                PrintWriter writer = new PrintWriter(
                        new OutputStreamWriter(closeableSocket.getOutputStream(), StandardCharsets.UTF_8), true)) {

            String json = reader.readLine();

            if (json == null || json.isBlank()) {
                return;
            }

            ChatMessage message = ChatMessageCodec.decode(json);

            if (ChatMessage.TYPE_PING.equals(message.type)) {
                writer.println(ChatMessageCodec.encode(node.createPong(message)));
                return;
            }

            node.handleMessage(message);

        } catch (Exception e) {
            System.out.println("Could not read incoming peer message: " + e.getMessage());
        }
    }
}
