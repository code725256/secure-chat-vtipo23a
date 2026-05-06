package com.example;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ChatMessageCodec {

    private static final String PREFIX = "MESH";

    private ChatMessageCodec() {
    }

    public static String encode(ChatMessage message) {
        return String.join("|",
                PREFIX,
                ChatProtocol.encode(value(message.type, ChatMessage.TYPE_MESSAGE)),
                ChatProtocol.encode(value(message.messageId, "")),
                ChatProtocol.encode(message.fromId),
                ChatProtocol.encode(message.toId),
                Integer.toString(message.ttl),
                Long.toString(message.timestamp),
                encodePath(message.path),
                ChatProtocol.encode(message.text),
                encodePeers(message.peers),
                ChatProtocol.encode(message.replyToMessageId),
                ChatProtocol.encode(message.status),
                encodePath(message.tracePath));
    }

    public static ChatMessage decode(String line) {
        String[] parts = line.split("\\|", -1);

        if ((parts.length != 8 && parts.length != 10 && parts.length != 13) || !PREFIX.equals(parts[0])) {
            throw new IllegalArgumentException("Invalid mesh packet");
        }

        ChatMessage message = new ChatMessage();

        if (parts.length == 8) {
            message.type = ChatMessage.TYPE_MESSAGE;
            message.messageId = ChatProtocol.decode(parts[1]);
            message.fromId = ChatProtocol.decode(parts[2]);
            message.toId = ChatProtocol.decode(parts[3]);
            message.ttl = Integer.parseInt(parts[4]);
            message.timestamp = Long.parseLong(parts[5]);
            message.path = decodePath(parts[6]);
            message.text = ChatProtocol.decode(parts[7]);
            return message;
        }

        message.type = ChatProtocol.decode(parts[1]);
        message.messageId = ChatProtocol.decode(parts[2]);
        message.fromId = ChatProtocol.decode(parts[3]);
        message.toId = ChatProtocol.decode(parts[4]);
        message.ttl = Integer.parseInt(parts[5]);
        message.timestamp = Long.parseLong(parts[6]);
        message.path = decodePath(parts[7]);
        message.text = ChatProtocol.decode(parts[8]);
        message.peers = decodePeers(parts[9]);

        if (parts.length == 13) {
            message.replyToMessageId = ChatProtocol.decode(parts[10]);
            message.status = ChatProtocol.decode(parts[11]);
            message.tracePath = decodePath(parts[12]);
        }

        return message;
    }

    private static String value(String value, String fallback) {
        return value == null ? fallback : value;
    }

    private static String encodePath(List<String> path) {
        if (path == null || path.isEmpty()) {
            return "";
        }

        List<String> encoded = new ArrayList<>();

        for (String item : path) {
            encoded.add(ChatProtocol.encode(item));
        }

        return String.join(",", encoded);
    }

    private static List<String> decodePath(String value) {
        List<String> result = new ArrayList<>();

        if (value == null || value.isBlank()) {
            return result;
        }

        String[] parts = value.split(",", -1);

        for (String part : parts) {
            if (!part.isBlank()) {
                result.add(ChatProtocol.decode(part));
            }
        }

        return result;
    }

    private static String encodePeers(Map<String, PeerAddress> peers) {
        if (peers == null || peers.isEmpty()) {
            return "";
        }

        List<String> encoded = new ArrayList<>();

        for (PeerAddress peer : peers.values()) {
            if (peer == null) {
                continue;
            }

            encoded.add(ChatProtocol.encode(peer.hostId)
                    + ","
                    + ChatProtocol.encode(peer.ip)
                    + ","
                    + peer.port);
        }

        return String.join(";", encoded);
    }

    private static Map<String, PeerAddress> decodePeers(String value) {
        Map<String, PeerAddress> result = new LinkedHashMap<>();

        if (value == null || value.isBlank()) {
            return result;
        }

        for (String record : value.split(";", -1)) {
            if (record.isBlank()) {
                continue;
            }

            String[] parts = record.split(",", -1);

            if (parts.length != 3) {
                continue;
            }

            try {
                String hostId = ChatProtocol.decode(parts[0]);
                String ip = ChatProtocol.decode(parts[1]);
                int port = Integer.parseInt(parts[2]);
                result.put(hostId, new PeerAddress(hostId, ip, port));
            } catch (Exception e) {
                // Ignore malformed peer records from the network.
            }
        }

        return result;
    }
}
