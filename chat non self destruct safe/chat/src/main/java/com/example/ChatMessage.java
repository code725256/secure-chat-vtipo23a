package com.example;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class ChatMessage {

    public static final String TYPE_MESSAGE = "MESSAGE";
    public static final String TYPE_PEERS = "PEERS";
    public static final String TYPE_HELLO = "HELLO";
    public static final String TYPE_ACK = "ACK";
    public static final String TYPE_DELIVERY_FAILED = "DELIVERY_FAILED";
    public static final String TYPE_PING = "PING";
    public static final String TYPE_PONG = "PONG";
    public static final String TYPE_TRACE_REQUEST = "TRACE_REQUEST";
    public static final String TYPE_TRACE_RESPONSE = "TRACE_RESPONSE";

    public String type;
    public String messageId;
    public String fromId;
    public String toId;
    public String text;
    public int ttl;
    public List<String> path;
    public long timestamp;
    public Map<String, PeerAddress> peers;
    public String replyToMessageId;
    public String status;
    public List<String> tracePath;

    public ChatMessage() {
        this.type = TYPE_MESSAGE;
        this.path = new ArrayList<>();
        this.tracePath = new ArrayList<>();
    }

    public ChatMessage(String messageId, String fromId, String toId, String text, int ttl, long timestamp) {
        this.type = TYPE_MESSAGE;
        this.messageId = messageId;
        this.fromId = fromId;
        this.toId = toId;
        this.text = text;
        this.ttl = ttl;
        this.path = new ArrayList<>();
        this.tracePath = new ArrayList<>();
        this.timestamp = timestamp;
    }
}
