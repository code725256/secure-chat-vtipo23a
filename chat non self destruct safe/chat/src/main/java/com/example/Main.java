package com.example;

import javax.swing.SwingUtilities;

public class Main {

    public static void main(String[] args) {
        if (args.length == 0) {
            SwingUtilities.invokeLater(() -> new SetupGUI().show());
            return;
        }

        if (args.length < 2) {
            printUsage();
            return;
        }

        String myId = args[0].trim();
        int port;

        try {
            port = Integer.parseInt(args[1]);
        } catch (NumberFormatException e) {
            System.out.println("Invalid port: " + args[1]);
            printUsage();
            return;
        }

        if (myId.isEmpty()) {
            System.out.println("myId must not be empty.");
            printUsage();
            return;
        }

        AppConfig config = AppConfig.load();
        config.myId = myId;
        config.myPort = port;
        RoutingTable routingTable = new RoutingTable();

        for (int i = 2; i < args.length; i++) {
            PeerAddress peer = parsePeer(args[i]);

            if (peer == null) {
                System.out.println("Skipping invalid peer: " + args[i]);
                continue;
            }

            routingTable.addRoute(peer.hostId, peer.ip, peer.port);
            if (config.bootstrapPeer.isBlank()) {
                config.bootstrapPeer = peer.hostId + ":" + peer.ip + ":" + peer.port;
            }
        }

        SwingUtilities.invokeLater(() -> launchChat(myId, port, routingTable, config));
    }

    static void launchChat(String myId, int port, RoutingTable routingTable) {
        AppConfig config = AppConfig.load();
        config.myId = myId;
        config.myPort = port;
        launchChat(myId, port, routingTable, config);
    }

    static void launchChat(String myId, int port, RoutingTable routingTable, AppConfig config) {
        PeerNode node = new PeerNode(myId, port, routingTable, new MessageStore(), config);
        ClientGUI gui = new ClientGUI(node);
        node.setGui(gui);
        node.start();
        gui.show();
    }

    static PeerAddress parsePeer(String value) {
        String[] parts = value.split(":", -1);

        if (parts.length != 3 || parts[0].isBlank() || parts[1].isBlank()) {
            return null;
        }

        try {
            return new PeerAddress(parts[0].trim(), parts[1].trim(), Integer.parseInt(parts[2].trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void printUsage() {
        System.out.println("Usage:");
        System.out.println("java -jar target/chat-1.0.jar <myId> <myPort> [peerId:peerIp:peerPort ...]");
        System.out.println();
        System.out.println("Example:");
        System.out.println("java -jar target/chat-1.0.jar host1 8081 host2:26.10.0.2:8082");
    }
}
