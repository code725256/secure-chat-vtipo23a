package com.example;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class PeerNode {

    private static final int DEFAULT_TTL = 16;

    private final String myId;
    private final int port;
    private final RoutingTable routingTable;
    private final MessageStore messageStore;
    private final PeerConnection peerConnection;
    private final DeliveryTracker deliveryTracker;
    private final ScheduledExecutorService scheduler;
    private final AppConfig config;
    private final PeerStatusTracker peerStatusTracker;
    private final PendingMessageQueue pendingMessageQueue;
    private final RetryScheduler retryScheduler;
    private final PeerHeartbeatScheduler heartbeatScheduler;
    private final Map<String, ChatMessage> outgoingMessages;
    private ClientGUI gui;
    private PeerServer server;

    public PeerNode(String myId, int port, RoutingTable routingTable, MessageStore messageStore) {
        this(myId, port, routingTable, messageStore, AppConfig.load());
    }

    public PeerNode(String myId, int port, RoutingTable routingTable, MessageStore messageStore, AppConfig config) {
        this.myId = myId;
        this.port = port;
        this.routingTable = routingTable;
        this.messageStore = messageStore;
        this.config = config == null ? new AppConfig() : config;
        this.peerConnection = new PeerConnection();
        this.peerStatusTracker = new PeerStatusTracker();
        this.pendingMessageQueue = new PendingMessageQueue(this.config.offlineSaveToDisk);
        this.pendingMessageQueue.load();
        this.retryScheduler = new RetryScheduler(this, this.config);
        this.heartbeatScheduler = new PeerHeartbeatScheduler(this);
        this.outgoingMessages = new ConcurrentHashMap<>();
        this.deliveryTracker = new DeliveryTracker(record -> {
            if (DeliveryTracker.STATUS_NO_ACK.equals(record.status)) {
                ChatMessage original = outgoingMessages.get(record.messageId);

                if (original != null) {
                    queueTemporaryFailure(original, "no ack", record.route);
                }
            }

            if (gui != null) {
                gui.updateDelivery(record);
            }
        });
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "delivery-timeouts");
            thread.setDaemon(true);
            return thread;
        });

        for (PeerAddress peer : routingTable.getAllRoutes().values()) {
            peerStatusTracker.ensurePeer(peer);
        }
    }

    public void setGui(ClientGUI gui) {
        this.gui = gui;
        restorePendingMessagesToGui();
    }

    public String getMyId() {
        return myId;
    }

    public int getPort() {
        return port;
    }

    public RoutingTable getRoutingTable() {
        return routingTable;
    }

    public AppConfig getConfig() {
        return config;
    }

    public PeerStatusTracker getPeerStatusTracker() {
        return peerStatusTracker;
    }

    public PendingMessageQueue getPendingMessageQueue() {
        return pendingMessageQueue;
    }

    public void start() {
        server = new PeerServer(port, this);
        server.start();
        scheduler.scheduleAtFixedRate(deliveryTracker::checkTimeouts, 1, 1, TimeUnit.SECONDS);
        heartbeatScheduler.start();
        if (config.offlineDeliveryEnabled) {
            retryScheduler.start();
        }
        logToGui("Known peers: " + routingTable.getAllRoutes().values());

        for (PeerAddress peer : routingTable.getAllRoutes().values()) {
            sendHello(peer);
        }
    }

    public void stop() {
        if (server != null) {
            server.stop();
        }

        scheduler.shutdownNow();
        heartbeatScheduler.stop();
        retryScheduler.stop();
    }

    public void sendMessage(String toId, String text) {
        ChatMessage message = new ChatMessage(
                UUID.randomUUID().toString(),
                myId,
                toId,
                text,
                DEFAULT_TTL,
                System.currentTimeMillis());

        message.type = ChatMessage.TYPE_MESSAGE;
        messageStore.markSeen(message.messageId);
        message.path.add(myId);
        outgoingMessages.put(message.messageId, copyMessage(message));
        deliveryTracker.track(message);

        if (myId.equals(toId)) {
            if (gui != null) {
                gui.showMessage(myId, text);
            }
            deliveryTracker.markDelivered(message.messageId, List.of(myId));
            return;
        }

        PeerStatus status = peerStatusTracker.get(toId);

        if (status != null && !status.online) {
            queueTemporaryFailure(message, "peer offline", message.path);
            return;
        }

        forwardMessage(message);
    }

    public void handleMessage(ChatMessage message) {
        if (!isValid(message)) {
            System.out.println("received invalid message");
            return;
        }

        String type = message.type == null || message.type.isBlank()
                ? ChatMessage.TYPE_MESSAGE
                : message.type;

        if (messageStore.seen(message.messageId)) {
            System.out.println("dropped duplicate " + message.messageId);
            return;
        }

        System.out.println("received " + type + " " + message.messageId + " from " + message.fromId);
        messageStore.markSeen(message.messageId);

        if (ChatMessage.TYPE_HELLO.equals(type)) {
            handleHello(message);
            return;
        }

        if (ChatMessage.TYPE_PEERS.equals(type)) {
            handlePeers(message);
            return;
        }

        if (ChatMessage.TYPE_ACK.equals(type)) {
            handleAck(message);
            return;
        }

        if (ChatMessage.TYPE_DELIVERY_FAILED.equals(type)) {
            handleDeliveryFailed(message);
            return;
        }

        if (ChatMessage.TYPE_TRACE_REQUEST.equals(type)) {
            handleTraceRequest(message);
            return;
        }

        if (ChatMessage.TYPE_TRACE_RESPONSE.equals(type)) {
            handleTraceResponse(message);
            return;
        }

        handleChatMessage(message);
    }

    public ChatMessage createPong(ChatMessage ping) {
        ChatMessage pong = controlMessage(ChatMessage.TYPE_PONG);
        pong.toId = ping.fromId;
        pong.replyToMessageId = ping.messageId;
        return pong;
    }

    public boolean checkBootstrap(PeerAddress peer) {
        boolean ok = peerConnection.ping(peer, myId);

        if (ok) {
            boolean becameOnline = peerStatusTracker.markOnline(peer);

            if (becameOnline) {
                retryPendingMessages(peer.hostId);
            }
        }

        if (config.pingLogs) {
            logToGui("PING " + peer + ": " + (ok ? "PONG" : "NO RESPONSE"));
        }

        refreshGuiPeers();
        return ok;
    }

    public boolean discoverPeer(PeerAddress peer) {
        if (peer == null || myId.equals(peer.hostId)) {
            return false;
        }

        if (!checkBootstrap(peer)) {
            return false;
        }

        if (routingTable.addIfAbsent(peer)) {
            peerStatusTracker.ensurePeer(peer);
            logNewPeer(peer);
            refreshGuiPeers();
        }

        sendHello(peer);
        return true;
    }

    public void sendHello(PeerAddress peer) {
        if (peer == null || myId.equals(peer.hostId)) {
            return;
        }

        ChatMessage message = controlMessage(ChatMessage.TYPE_HELLO);
        message.peers = new LinkedHashMap<>();
        PeerAddress self = selfAddress();
        message.peers.put(self.hostId, self);
        sendToPeer(peer, message);
    }

    public void sendPeers(PeerAddress peer) {
        if (peer == null || myId.equals(peer.hostId)) {
            return;
        }

        ChatMessage message = controlMessage(ChatMessage.TYPE_PEERS);
        message.peers = routingTable.getAllRoutes();
        sendToPeer(peer, message);
    }

    public void broadcastPeers(Map<String, PeerAddress> peers) {
        broadcastPeers(peers, null);
    }

    public void forwardMessage(ChatMessage message) {
        ensurePath(message);

        if (!config.allowRelay && !myId.equals(message.fromId)) {
            String reason = "relay disabled by node " + myId;
            System.out.println(reason);
            failMessage(message, reason, withReason(message.path, reason));
            return;
        }

        message.ttl--;

        if (message.ttl <= 0) {
            System.out.println("ttl expired " + message.messageId);
            failMessage(message, "ttl expired", withReason(message.path, "ttl expired"));
            return;
        }

        int sent = 0;
        int attempted = 0;
        PeerAddress route = routingTable.getRoute(message.toId);

        if (route != null && !message.path.contains(route.hostId)) {
            attempted++;
            if (sendToPeer(route, message)) {
                sent++;
            }
        } else {
            for (PeerAddress peer : routingTable.getAllRoutes().values()) {
                if (message.path.contains(peer.hostId)) {
                    continue;
                }

                attempted++;
                if (sendToPeer(peer, message)) {
                    sent++;
                }
            }
        }

        if (sent == 0) {
            String reason = attempted == 0 ? "route not found" : "socket connection failed";
            failMessage(message, reason, withReason(message.path, reason));
        }
    }

    private void handleChatMessage(ChatMessage message) {
        ensurePath(message);

        if (!message.path.contains(myId)) {
            message.path.add(myId);
        }

        if (myId.equals(message.toId)) {
            if (gui != null) {
                gui.showMessage(message.fromId, message.text);
            }

            sendAck(message);
            return;
        }

        forwardMessage(message);
    }

    private void handleAck(ChatMessage message) {
        if (myId.equals(message.toId)) {
            deliveryTracker.markDelivered(message.replyToMessageId, message.tracePath);
            pendingMessageQueue.remove(message.replyToMessageId);
            outgoingMessages.remove(message.replyToMessageId);
            if (gui != null && gui.isShowRoute()) {
                gui.showSystemMessage("route: " + formatRoute(message.tracePath));
            }
            return;
        }

        sendBackByTrace(message);
    }

    private void handleDeliveryFailed(ChatMessage message) {
        if (myId.equals(message.toId)) {
            ChatMessage original = outgoingMessages.get(message.replyToMessageId);

            if (original != null && isTemporaryFailure(message.status)) {
                queueTemporaryFailure(original, message.status, message.tracePath);
            } else {
                deliveryTracker.markFailed(message.replyToMessageId, message.status, message.tracePath);
                pendingMessageQueue.remove(message.replyToMessageId);
                outgoingMessages.remove(message.replyToMessageId);
            }
            return;
        }

        sendBackByTrace(message);
    }

    private void handleTraceRequest(ChatMessage message) {
        if (myId.equals(message.toId)) {
            ChatMessage response = controlMessage(ChatMessage.TYPE_TRACE_RESPONSE);
            response.toId = message.fromId;
            response.replyToMessageId = message.messageId;
            response.tracePath = new ArrayList<>(message.path);
            response.tracePath.add(myId);
            sendBackByTrace(response);
            return;
        }

        handleChatMessage(message);
    }

    private void handleTraceResponse(ChatMessage message) {
        if (myId.equals(message.toId)) {
            if (gui != null) {
                gui.showSystemMessage("trace: " + formatRoute(message.tracePath));
            }
            return;
        }

        sendBackByTrace(message);
    }

    private void handleHello(ChatMessage message) {
        PeerAddress sender = peerFromMessage(message);

        if (sender != null && !myId.equals(sender.hostId)) {
            boolean becameOnline = peerStatusTracker.markOnline(sender);

            if (routingTable.addIfAbsent(sender)) {
                peerStatusTracker.ensurePeer(sender);
                logNewPeer(sender);
                refreshGuiPeers();
            }

            if (becameOnline) {
                retryPendingMessages(sender.hostId);
            }

            sendPeers(sender);
        }
    }

    private void handlePeers(ChatMessage message) {
        Map<String, PeerAddress> receivedPeers = message.peers == null
                ? Map.of()
                : message.peers;
        System.out.println("RECEIVED PEERS: " + receivedPeers.size());
        logDiscovery("RECEIVED PEERS: " + receivedPeers.size());

        Map<String, PeerAddress> newPeers = new LinkedHashMap<>();

        for (PeerAddress peer : receivedPeers.values()) {
            if (peer == null || myId.equals(peer.hostId)) {
                continue;
            }

            if (routingTable.addIfAbsent(peer)) {
                peerStatusTracker.ensurePeer(peer);
                newPeers.put(peer.hostId, peer);
                logNewPeer(peer);
                System.out.println("CONNECTING TO NEW PEER: " + peer.hostId + " " + peer.ip + ":" + peer.port);
                logDiscovery("CONNECTING TO PEER: " + peer.hostId + " " + peer.ip + ":" + peer.port);
                sendHello(peer);
            }
        }

        if (!newPeers.isEmpty()) {
            refreshGuiPeers();
            broadcastPeers(newPeers, message.fromId);
        }
    }

    private void sendAck(ChatMessage deliveredMessage) {
        ChatMessage ack = controlMessage(ChatMessage.TYPE_ACK);
        ack.toId = deliveredMessage.fromId;
        ack.replyToMessageId = deliveredMessage.replyToMessageId == null || deliveredMessage.replyToMessageId.isBlank()
                ? deliveredMessage.messageId
                : deliveredMessage.replyToMessageId;
        ack.status = DeliveryTracker.STATUS_DELIVERED;
        ack.tracePath = new ArrayList<>(deliveredMessage.path);
        sendBackByTrace(ack);
    }

    private void failMessage(ChatMessage original, String reason, List<String> route) {
        if (myId.equals(original.fromId)) {
            ChatMessage trackedOriginal = outgoingMessages.getOrDefault(original.messageId, original);

            if (isTemporaryFailure(reason)) {
                queueTemporaryFailure(trackedOriginal, reason, route);
            } else {
                deliveryTracker.markFailed(trackedOriginal.messageId, reason, route);
                pendingMessageQueue.remove(trackedOriginal.messageId);
            }
            return;
        }

        ChatMessage failed = controlMessage(ChatMessage.TYPE_DELIVERY_FAILED);
        failed.toId = original.fromId;
        failed.replyToMessageId = original.messageId;
        failed.status = reason;
        failed.tracePath = route;
        sendBackByTrace(failed);
    }

    private void sendBackByTrace(ChatMessage message) {
        List<String> trace = message.tracePath == null ? List.of() : message.tracePath;
        int index = trace.indexOf(myId);

        if (index <= 0) {
            if (myId.equals(message.toId)) {
                if (ChatMessage.TYPE_ACK.equals(message.type)) {
                    deliveryTracker.markDelivered(message.replyToMessageId, message.tracePath);
                    pendingMessageQueue.remove(message.replyToMessageId);
                    outgoingMessages.remove(message.replyToMessageId);
                } else if (ChatMessage.TYPE_DELIVERY_FAILED.equals(message.type)) {
                    ChatMessage original = outgoingMessages.get(message.replyToMessageId);

                    if (original != null && isTemporaryFailure(message.status)) {
                        queueTemporaryFailure(original, message.status, message.tracePath);
                    } else {
                        deliveryTracker.markFailed(message.replyToMessageId, message.status, message.tracePath);
                        pendingMessageQueue.remove(message.replyToMessageId);
                    }
                }
            }
            return;
        }

        String previousHop = trace.get(index - 1);
        PeerAddress next = routingTable.getRoute(previousHop);

        if (next == null) {
            System.out.println("route not found for reverse hop " + previousHop);
            return;
        }

        sendToPeer(next, message);
    }

    private void broadcastPeers(Map<String, PeerAddress> peers, String excludeHostId) {
        if (peers == null || peers.isEmpty()) {
            return;
        }

        for (PeerAddress peer : routingTable.getAllRoutes().values()) {
            if (myId.equals(peer.hostId) || peer.hostId.equals(excludeHostId)) {
                continue;
            }

            ChatMessage message = controlMessage(ChatMessage.TYPE_PEERS);
            message.peers = peers;
            message.path.add(myId);
            sendToPeer(peer, message);
        }
    }

    private boolean sendToPeer(PeerAddress peer, ChatMessage message) {
        try {
            peerConnection.send(peer, message);
            System.out.println("forwarded " + message.messageId + " to " + peer.hostId + " " + peer.ip + ":" + peer.port);
            if (config.routingLogs) {
                logToGui("forwarded " + message.type + " to " + peer.hostId);
            }
            return true;
        } catch (Exception e) {
            System.out.println("forward failed " + message.messageId + " to " + peer + ": " + e.getMessage());
            logToGui("network error: " + peer + " - " + e.getMessage());
            return false;
        }
    }

    private ChatMessage controlMessage(String type) {
        ChatMessage message = new ChatMessage();
        message.type = type;
        message.messageId = UUID.randomUUID().toString();
        message.fromId = myId;
        message.toId = "";
        message.text = "";
        message.ttl = DEFAULT_TTL;
        message.timestamp = System.currentTimeMillis();
        return message;
    }

    private PeerAddress peerFromMessage(ChatMessage message) {
        if (message.peers != null) {
            PeerAddress peer = message.peers.get(message.fromId);

            if (peer != null) {
                return peer;
            }
        }

        return routingTable.getRoute(message.fromId);
    }

    private PeerAddress selfAddress() {
        return new PeerAddress(myId, NetworkInfoUtil.getPreferredIp(), port);
    }

    private void ensurePath(ChatMessage message) {
        if (message.path == null) {
            message.path = new ArrayList<>();
        }
    }

    private List<String> withReason(List<String> route, String reason) {
        List<String> result = route == null ? new ArrayList<>() : new ArrayList<>(route);
        result.add(reason);
        return result;
    }

    private String formatRoute(List<String> route) {
        if (route == null || route.isEmpty()) {
            return "";
        }

        return String.join(" -> ", route);
    }

    private void logNewPeer(PeerAddress peer) {
        System.out.println("NEW PEER DISCOVERED: " + peer.hostId + " " + peer.ip + ":" + peer.port);
        logDiscovery("NEW PEER DISCOVERED: " + peer.hostId + " " + peer.ip + ":" + peer.port);
    }

    private void refreshGuiPeers() {
        if (gui != null) {
            gui.refreshPeers();
        }
    }

    private boolean isValid(ChatMessage message) {
        return message != null
                && message.messageId != null
                && !message.messageId.isBlank()
                && message.fromId != null;
    }

    private void logToGui(String text) {
        if (gui != null && config.showSystemLog) {
            gui.showSystemMessage(text);
        }
    }

    private void logDiscovery(String text) {
        if (config.discoveryLogs) {
            logToGui(text);
        }
    }

    public void heartbeatPeers() {
        for (PeerAddress peer : routingTable.getAllRoutes().values()) {
            peerStatusTracker.ensurePeer(peer);
            boolean ok = peerConnection.ping(peer, myId);

            if (ok) {
                boolean becameOnline = peerStatusTracker.markOnline(peer);

                if (becameOnline) {
                    retryPendingMessages(peer.hostId);
                }
            }

            if (config.pingLogs) {
                logToGui("PING " + peer.hostId + ": " + (ok ? "PONG" : "NO RESPONSE"));
            }
        }

        peerStatusTracker.refreshOfflineState();
        refreshGuiPeers();
    }

    public void retryPendingMessagesForOnlinePeers() {
        if (!config.offlineDeliveryEnabled) {
            return;
        }

        for (PendingMessage pending : pendingMessageQueue.getAll()) {
            PeerStatus status = peerStatusTracker.get(pending.toId);

            if (status != null && status.online) {
                retryPendingMessage(pending);
            }
        }
    }

    public void retryPendingMessages(String peerId) {
        if (!config.offlineDeliveryEnabled) {
            return;
        }

        for (PendingMessage pending : pendingMessageQueue.getMessagesForPeer(peerId)) {
            retryPendingMessage(pending);
        }
    }

    public void retryPendingNow() {
        retryPendingMessagesForOnlinePeers();
    }

    public void applyOfflineSettings() {
        pendingMessageQueue.setSaveToDisk(config.offlineSaveToDisk);
        retryScheduler.stop();

        if (config.offlineDeliveryEnabled) {
            retryScheduler.start();
        }
    }

    private void retryPendingMessage(PendingMessage pending) {
        if (pending == null || pending.message == null) {
            return;
        }

        if (config.offlineMaxRetryCount > 0 && pending.retryCount >= config.offlineMaxRetryCount) {
            deliveryTracker.markFailed(
                    pending.messageId,
                    "max retry count exceeded",
                    pending.message.path);
            pendingMessageQueue.remove(pending.messageId);
            return;
        }

        pendingMessageQueue.updateRetry(pending.messageId, "retrying");
        ChatMessage retry = copyMessage(pending.message);
        retry.messageId = UUID.randomUUID().toString();
        retry.replyToMessageId = pending.messageId;
        retry.ttl = DEFAULT_TTL;
        retry.path = new ArrayList<>();
        retry.path.add(myId);
        outgoingMessages.put(retry.messageId, copyMessage(pending.message));
        outgoingMessages.put(pending.messageId, copyMessage(pending.message));
        deliveryTracker.markRetrying(pending.messageId, retry.path);
        forwardMessage(retry);
    }

    private void queueTemporaryFailure(ChatMessage message, String reason, List<String> route) {
        if (!config.offlineDeliveryEnabled || !myId.equals(message.fromId)) {
            deliveryTracker.markFailed(message.messageId, reason, route);
            return;
        }

        outgoingMessages.put(message.messageId, copyMessage(message));
        pendingMessageQueue.add(message, reason);

        PeerStatus status = peerStatusTracker.get(message.toId);

        if (status != null && !status.online) {
            deliveryTracker.markWaiting(message.messageId, reason, route);
        } else {
            deliveryTracker.markQueued(message.messageId, reason, route);
        }
    }

    private boolean isTemporaryFailure(String reason) {
        if (reason == null) {
            return true;
        }

        String value = reason.toLowerCase();
        return value.contains("route not found")
                || value.contains("peer offline")
                || value.contains("socket connection failed")
                || value.contains("ttl expired")
                || value.contains("no ack")
                || value.contains("network error");
    }

    private void restorePendingMessagesToGui() {
        for (PendingMessage pending : pendingMessageQueue.getAll()) {
            if (pending.message != null && myId.equals(pending.message.fromId)) {
                outgoingMessages.put(pending.messageId, copyMessage(pending.message));
                deliveryTracker.trackPending(pending, DeliveryTracker.STATUS_QUEUED);
            }
        }
    }

    private ChatMessage copyMessage(ChatMessage source) {
        return ChatMessageCodec.decode(ChatMessageCodec.encode(source));
    }
}
