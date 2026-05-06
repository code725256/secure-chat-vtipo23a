package com.example;

public class PeerStatus {

    public final PeerAddress peer;
    public volatile boolean online;
    public volatile long lastPongAt;

    public PeerStatus(PeerAddress peer) {
        this.peer = peer;
    }

    public String label() {
        return (online ? "[ON]  " : "[OFF] ")
                + peer.hostId
                + " "
                + peer.ip
                + ":"
                + peer.port;
    }
}
