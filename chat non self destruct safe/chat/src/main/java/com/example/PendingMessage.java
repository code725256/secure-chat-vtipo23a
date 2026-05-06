package com.example;

public class PendingMessage {

    public String messageId;
    public ChatMessage message;
    public String toId;
    public long createdAt;
    public long lastRetryAt;
    public int retryCount;
    public String lastReason;

    public PendingMessage() {
    }

    public PendingMessage(ChatMessage message, String reason) {
        this.messageId = message.messageId;
        this.message = message;
        this.toId = message.toId;
        this.createdAt = System.currentTimeMillis();
        this.lastRetryAt = 0;
        this.retryCount = 0;
        this.lastReason = reason == null ? "" : reason;
    }
}
