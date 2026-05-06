package com.example;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class MessageStore {

    private final Set<String> seenMessages = ConcurrentHashMap.newKeySet();

    public boolean seen(String messageId) {
        return messageId != null && seenMessages.contains(messageId);
    }

    public void markSeen(String messageId) {
        if (messageId != null && !messageId.isBlank()) {
            seenMessages.add(messageId);
        }
    }
}
