package com.example;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public class PeerConnection {

    private static final int CONNECT_TIMEOUT_MS = 3000;
    private static final int READ_TIMEOUT_MS = 3000;

    public void send(PeerAddress address, ChatMessage message) throws Exception {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(address.ip, address.port), CONNECT_TIMEOUT_MS);

            try (PrintWriter writer = new PrintWriter(
                    new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true)) {
                writer.println(ChatMessageCodec.encode(message));
            }
        }
    }

    public boolean ping(PeerAddress address, String myId) {
        ChatMessage ping = new ChatMessage();
        ping.type = ChatMessage.TYPE_PING;
        ping.messageId = java.util.UUID.randomUUID().toString();
        ping.fromId = myId;
        ping.toId = address.hostId;
        ping.timestamp = System.currentTimeMillis();

        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(address.ip, address.port), CONNECT_TIMEOUT_MS);
            socket.setSoTimeout(READ_TIMEOUT_MS);

            PrintWriter writer = new PrintWriter(
                    new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));

            writer.println(ChatMessageCodec.encode(ping));
            String line = reader.readLine();

            if (line == null || line.isBlank()) {
                return false;
            }

            ChatMessage response = ChatMessageCodec.decode(line);
            return ChatMessage.TYPE_PONG.equals(response.type)
                    && ping.messageId.equals(response.replyToMessageId);
        } catch (Exception e) {
            return false;
        }
    }
}
