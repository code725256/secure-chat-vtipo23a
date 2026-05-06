package com.example;

public class PeerAddress {

    public String hostId;
    public String ip;
    public int port;

    public PeerAddress() {
    }

    public PeerAddress(String hostId, String ip, int port) {
        this.hostId = hostId;
        this.ip = ip;
        this.port = port;
    }

    public String toString() {
        return hostId + "@" + ip + ":" + port;
    }
}
