package com.example;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class PeerStatusTracker {

    private static final long OFFLINE_AFTER_MS = 15_000;

    private final Map<String, PeerStatus> statuses = new ConcurrentHashMap<>();

    public void ensurePeer(PeerAddress peer) {
        if (peer == null || peer.hostId == null || peer.hostId.isBlank()) {
            return;
        }

        statuses.putIfAbsent(peer.hostId, new PeerStatus(peer));
    }

    public boolean markOnline(PeerAddress peer) {
        ensurePeer(peer);
        PeerStatus status = statuses.get(peer.hostId);

        if (status != null) {
            boolean becameOnline = !status.online;
            status.online = true;
            status.lastPongAt = System.currentTimeMillis();
            return becameOnline;
        }

        return false;
    }

    public void refreshOfflineState() {
        long now = System.currentTimeMillis();

        for (PeerStatus status : statuses.values()) {
            if (status.lastPongAt <= 0 || now - status.lastPongAt > OFFLINE_AFTER_MS) {
                status.online = false;
            }
        }
    }

    public PeerStatus get(String hostId) {
        return statuses.get(hostId);
    }

    public List<PeerStatus> getAll() {
        List<PeerStatus> result = new ArrayList<>(statuses.values());
        result.sort(Comparator.comparing(item -> item.peer.hostId));
        return result;
    }
}
