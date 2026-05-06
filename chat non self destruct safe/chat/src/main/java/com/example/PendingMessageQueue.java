package com.example;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class PendingMessageQueue {

    private static final Path FILE = Paths.get("pending_messages.db");

    private final Map<String, PendingMessage> messages = new ConcurrentHashMap<>();
    private volatile boolean saveToDisk;

    public PendingMessageQueue(boolean saveToDisk) {
        this.saveToDisk = saveToDisk;
    }

    public void setSaveToDisk(boolean saveToDisk) {
        this.saveToDisk = saveToDisk;
        save();
    }

    public synchronized void add(ChatMessage message, String reason) {
        if (message == null || message.messageId == null || message.fromId == null) {
            return;
        }

        PendingMessage existing = messages.get(message.messageId);

        if (existing != null) {
            existing.lastReason = reason == null ? "" : reason;
            save();
            return;
        }

        messages.put(message.messageId, new PendingMessage(copyMessage(message), reason));
        save();
    }

    public synchronized void remove(String messageId) {
        if (messageId != null) {
            messages.remove(messageId);
            save();
        }
    }

    public List<PendingMessage> getMessagesForPeer(String peerId) {
        List<PendingMessage> result = new ArrayList<>();

        for (PendingMessage message : messages.values()) {
            if (peerId != null && peerId.equals(message.toId)) {
                result.add(message);
            }
        }

        return result;
    }

    public List<PendingMessage> getAll() {
        return new ArrayList<>(messages.values());
    }

    public boolean contains(String messageId) {
        return messageId != null && messages.containsKey(messageId);
    }

    public synchronized void updateRetry(String messageId, String reason) {
        PendingMessage message = messages.get(messageId);

        if (message == null) {
            return;
        }

        message.retryCount++;
        message.lastRetryAt = System.currentTimeMillis();
        message.lastReason = reason == null ? "" : reason;
        save();
    }

    public synchronized void load() {
        messages.clear();

        if (!saveToDisk || !Files.exists(FILE)) {
            return;
        }

        try {
            for (String line : Files.readAllLines(FILE, StandardCharsets.UTF_8)) {
                if (line == null || line.isBlank()) {
                    continue;
                }

                PendingMessage message = decode(line);

                if (message != null && message.messageId != null) {
                    messages.put(message.messageId, message);
                }
            }
        } catch (Exception e) {
            System.out.println("Could not load pending_messages.db: " + e.getMessage());
        }
    }

    public synchronized void save() {
        if (!saveToDisk) {
            return;
        }

        try {
            List<String> lines = new ArrayList<>();

            for (PendingMessage message : messages.values()) {
                lines.add(encode(message));
            }

            Files.write(FILE, lines, StandardCharsets.UTF_8);
        } catch (Exception e) {
            System.out.println("Could not save pending_messages.db: " + e.getMessage());
        }
    }

    private String encode(PendingMessage pending) {
        return String.join("|",
                ChatProtocol.encode(pending.messageId),
                ChatProtocol.encode(pending.toId),
                Long.toString(pending.createdAt),
                Long.toString(pending.lastRetryAt),
                Integer.toString(pending.retryCount),
                ChatProtocol.encode(pending.lastReason),
                ChatProtocol.encode(ChatMessageCodec.encode(pending.message)));
    }

    private PendingMessage decode(String line) {
        String[] parts = line.split("\\|", -1);

        if (parts.length != 7) {
            return null;
        }

        try {
            PendingMessage pending = new PendingMessage();
            pending.messageId = ChatProtocol.decode(parts[0]);
            pending.toId = ChatProtocol.decode(parts[1]);
            pending.createdAt = Long.parseLong(parts[2]);
            pending.lastRetryAt = Long.parseLong(parts[3]);
            pending.retryCount = Integer.parseInt(parts[4]);
            pending.lastReason = ChatProtocol.decode(parts[5]);
            pending.message = ChatMessageCodec.decode(ChatProtocol.decode(parts[6]));
            return pending;
        } catch (Exception e) {
            return null;
        }
    }

    private ChatMessage copyMessage(ChatMessage source) {
        return ChatMessageCodec.decode(ChatMessageCodec.encode(source));
    }
}
