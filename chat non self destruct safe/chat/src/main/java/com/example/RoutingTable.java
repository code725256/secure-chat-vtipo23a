package com.example;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class RoutingTable {

    private final Map<String, PeerAddress> routes = new ConcurrentHashMap<>();

    public void addRoute(String hostId, String ip, int port) {
        if (hostId == null || hostId.isBlank() || ip == null || ip.isBlank()) {
            return;
        }

        routes.put(hostId, new PeerAddress(hostId, ip, port));
    }

    public boolean addIfAbsent(PeerAddress peer) {
        if (peer == null
                || peer.hostId == null
                || peer.hostId.isBlank()
                || peer.ip == null
                || peer.ip.isBlank()) {
            return false;
        }

        return routes.putIfAbsent(peer.hostId, new PeerAddress(peer.hostId, peer.ip, peer.port)) == null;
    }

    public PeerAddress getRoute(String hostId) {
        return routes.get(hostId);
    }

    public boolean hasRoute(String hostId) {
        return routes.containsKey(hostId);
    }

    public Map<String, PeerAddress> getAllRoutes() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(routes));
    }
}
