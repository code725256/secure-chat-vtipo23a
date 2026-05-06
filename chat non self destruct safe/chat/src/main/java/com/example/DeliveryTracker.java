package com.example;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class DeliveryTracker {

    public static final String STATUS_SENDING = "SENDING";
    public static final String STATUS_DELIVERED = "DELIVERED";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_NO_ACK = "NO_ACK";
    public static final String STATUS_QUEUED = "QUEUED";
    public static final String STATUS_WAITING_FOR_PEER = "WAITING_FOR_PEER";
    public static final String STATUS_RETRYING = "RETRYING";

    private static final long ACK_TIMEOUT_MS = 10_000;

    private final Map<String, DeliveryRecord> records = new ConcurrentHashMap<>();
    private final Listener listener;

    public DeliveryTracker(Listener listener) {
        this.listener = listener;
    }

    public void track(ChatMessage msg) {
        DeliveryRecord record = new DeliveryRecord(
                msg.messageId,
                msg.fromId,
                msg.toId,
                msg.text,
                System.currentTimeMillis(),
                STATUS_SENDING,
                copy(msg.path),
                "");
        records.put(msg.messageId, record);
        notifyChanged(record);
    }

    public void trackPending(PendingMessage pendingMessage, String status) {
        ChatMessage msg = pendingMessage.message;
        DeliveryRecord record = new DeliveryRecord(
                msg.messageId,
                msg.fromId,
                msg.toId,
                msg.text,
                pendingMessage.createdAt,
                status,
                copy(msg.path),
                pendingMessage.lastReason);
        records.put(msg.messageId, record);
        notifyChanged(record);
    }

    public void markDelivered(String messageId, List<String> route) {
        DeliveryRecord record = records.get(messageId);

        if (record == null) {
            return;
        }

        record.status = STATUS_DELIVERED;
        record.route = copy(route);
        record.reason = "";
        notifyChanged(record);
    }

    public void markFailed(String messageId, String reason, List<String> route) {
        markStatus(messageId, STATUS_FAILED, reason, route);
    }

    public void markQueued(String messageId, String reason, List<String> route) {
        markStatus(messageId, STATUS_QUEUED, reason, route);
    }

    public void markWaiting(String messageId, String reason, List<String> route) {
        markStatus(messageId, STATUS_WAITING_FOR_PEER, reason, route);
    }

    public void markRetrying(String messageId, List<String> route) {
        markStatus(messageId, STATUS_RETRYING, "", route);
    }

    public void markNoAck(String messageId, List<String> route) {
        markStatus(messageId, STATUS_NO_ACK, "", route);
    }

    private void markStatus(String messageId, String status, String reason, List<String> route) {
        DeliveryRecord record = records.get(messageId);

        if (record == null) {
            return;
        }

        record.status = status;
        record.route = copy(route);
        record.reason = reason == null ? "" : reason;
        notifyChanged(record);
    }

    public void checkTimeouts() {
        long now = System.currentTimeMillis();

        for (DeliveryRecord record : records.values()) {
            if (!STATUS_SENDING.equals(record.status)) {
                continue;
            }

            if (now - record.timestamp >= ACK_TIMEOUT_MS) {
                record.status = STATUS_NO_ACK;
                notifyChanged(record);
            }
        }
    }

    private void notifyChanged(DeliveryRecord record) {
        if (listener != null) {
            listener.onDeliveryChanged(record);
        }
    }

    private List<String> copy(List<String> route) {
        if (route == null) {
            return new ArrayList<>();
        }

        return new ArrayList<>(route);
    }

    public interface Listener {
        void onDeliveryChanged(DeliveryRecord record);
    }

    public static class DeliveryRecord {
        public final String messageId;
        public final String fromId;
        public final String toId;
        public final String text;
        public final long timestamp;
        public volatile String status;
        public volatile List<String> route;
        public volatile String reason;

        DeliveryRecord(
                String messageId,
                String fromId,
                String toId,
                String text,
                long timestamp,
                String status,
                List<String> route,
                String reason) {
            this.messageId = messageId;
            this.fromId = fromId;
            this.toId = toId;
            this.text = text;
            this.timestamp = timestamp;
            this.status = status;
            this.route = route;
            this.reason = reason;
        }
    }
}
