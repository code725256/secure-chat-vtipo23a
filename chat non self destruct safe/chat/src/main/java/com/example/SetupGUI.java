package com.example;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;

public class SetupGUI {

    private final JFrame frame;
    private final AppConfig config;
    private final JTextField myIdField;
    private final JTextField myPortField;
    private final JTextField bootstrapPeerField;
    private final JTextField peerNameField;
    private final JTextField peerIpField;
    private final JTextField peerPortField;

    public SetupGUI() {
        this.config = AppConfig.load();
        this.frame = new JFrame(ChatProtocol.APP_NAME + " Mesh Setup");
        this.myIdField = new JTextField(config.myId);
        this.myPortField = new JTextField(Integer.toString(config.myPort));
        this.bootstrapPeerField = new JTextField(config.bootstrapPeer);
        this.peerNameField = new JTextField();
        this.peerIpField = new JTextField();
        this.peerPortField = new JTextField();

        createWindow();
    }

    public void show() {
        frame.setVisible(true);
    }

    private void createWindow() {
        JLabel title = new JLabel(ChatProtocol.APP_NAME + " Mesh Setup");
        title.setFont(new Font("Segoe UI", Font.BOLD, 22));

        JLabel subtitle = new JLabel("Configure this node and one optional bootstrap peer");
        subtitle.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        subtitle.setForeground(new Color(90, 98, 115));

        JPanel header = new JPanel(new BorderLayout(0, 4));
        header.setBorder(BorderFactory.createEmptyBorder(16, 18, 12, 18));
        header.add(title, BorderLayout.NORTH);
        header.add(subtitle, BorderLayout.SOUTH);

        JPanel nodeFields = new JPanel(new GridLayout(3, 2, 10, 10));
        nodeFields.setBorder(BorderFactory.createTitledBorder("Node"));
        nodeFields.add(new JLabel("My ID"));
        nodeFields.add(myIdField);
        nodeFields.add(new JLabel("My Port"));
        nodeFields.add(myPortField);
        nodeFields.add(new JLabel("Bootstrap peer (advanced)"));
        nodeFields.add(bootstrapPeerField);

        JPanel simpleBootstrap = new JPanel(new GridLayout(4, 2, 10, 10));
        simpleBootstrap.setBorder(BorderFactory.createTitledBorder("Build bootstrap"));
        simpleBootstrap.add(new JLabel("Peer name"));
        simpleBootstrap.add(peerNameField);
        simpleBootstrap.add(new JLabel("Peer IP"));
        simpleBootstrap.add(peerIpField);
        simpleBootstrap.add(new JLabel("Peer port"));
        simpleBootstrap.add(peerPortField);
        JButton buildButton = new JButton("Build bootstrap");
        simpleBootstrap.add(new JLabel(""));
        simpleBootstrap.add(buildButton);

        JPanel center = new JPanel(new GridLayout(1, 2, 10, 0));
        center.setBorder(BorderFactory.createEmptyBorder(0, 18, 12, 18));
        center.add(nodeFields);
        center.add(simpleBootstrap);

        JButton startButton = new JButton("Start");
        JButton checkButton = new JButton("Check bootstrap");
        JButton exitButton = new JButton("Exit");
        styleButton(startButton, true);
        styleButton(checkButton, false);
        styleButton(exitButton, false);

        JPanel buttons = new JPanel(new GridLayout(1, 3, 10, 0));
        buttons.setBorder(BorderFactory.createEmptyBorder(0, 18, 18, 18));
        buttons.add(startButton);
        buttons.add(checkButton);
        buttons.add(exitButton);

        JPanel root = new JPanel(new BorderLayout());
        root.add(header, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        root.add(buttons, BorderLayout.SOUTH);

        frame.setContentPane(root);
        frame.setSize(new Dimension(760, 360));
        frame.setLocationRelativeTo(null);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        buildButton.addActionListener(e -> buildBootstrap());
        startButton.addActionListener(e -> startChat());
        checkButton.addActionListener(e -> checkBootstrap());
        exitButton.addActionListener(e -> System.exit(0));
    }

    private void buildBootstrap() {
        String name = peerNameField.getText().trim();
        String ip = peerIpField.getText().trim();
        String port = peerPortField.getText().trim();

        if (name.isEmpty() || ip.isEmpty() || port.isEmpty()) {
            showError("Peer name, IP and port are required.");
            return;
        }

        try {
            Integer.parseInt(port);
        } catch (NumberFormatException e) {
            showError("Peer port must be a number.");
            return;
        }

        bootstrapPeerField.setText(name + ":" + ip + ":" + port);
    }

    private void checkBootstrap() {
        PeerAddress peer = parseBootstrap();

        if (peer == null) {
            return;
        }

        PeerConnection connection = new PeerConnection();
        String myId = myIdField.getText().trim().isEmpty() ? "setup" : myIdField.getText().trim();

        if (connection.ping(peer, myId)) {
            JOptionPane.showMessageDialog(frame, "Contact OK.");
        } else {
            JOptionPane.showMessageDialog(frame, "No contact.");
        }
    }

    private void startChat() {
        String myId = myIdField.getText().trim();

        if (myId.isEmpty()) {
            showError("My ID must not be empty.");
            return;
        }

        int port;

        try {
            port = Integer.parseInt(myPortField.getText().trim());
        } catch (NumberFormatException e) {
            showError("My Port must be a number.");
            return;
        }

        if (port < 1 || port > 65535) {
            showError("My Port must be between 1 and 65535.");
            return;
        }

        RoutingTable routingTable = new RoutingTable();
        String bootstrapPeer = bootstrapPeerField.getText().trim();

        if (!bootstrapPeer.isEmpty()) {
            PeerAddress peer = Main.parsePeer(bootstrapPeer);

            if (peer == null) {
                showError("Invalid bootstrap peer:\n" + bootstrapPeer + "\n\nExpected format: hostId:ip:port");
                return;
            }

            routingTable.addRoute(peer.hostId, peer.ip, peer.port);
        }

        config.myId = myId;
        config.myPort = port;
        config.bootstrapPeer = bootstrapPeer;
        config.save();

        Main.launchChat(myId, port, routingTable, config);
        frame.dispose();
    }

    private PeerAddress parseBootstrap() {
        String bootstrapPeer = bootstrapPeerField.getText().trim();

        if (bootstrapPeer.isEmpty()) {
            showError("Bootstrap peer is empty.");
            return null;
        }

        PeerAddress peer = Main.parsePeer(bootstrapPeer);

        if (peer == null) {
            showError("Invalid bootstrap peer:\n" + bootstrapPeer + "\n\nExpected format: hostId:ip:port");
        }

        return peer;
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(frame, message, ChatProtocol.APP_NAME, JOptionPane.ERROR_MESSAGE);
    }

    private void styleButton(JButton button, boolean primary) {
        button.setFont(new Font("Segoe UI", Font.BOLD, 13));
        button.setFocusPainted(false);
        button.setBackground(primary ? new Color(46, 92, 255) : new Color(236, 240, 246));
        button.setForeground(primary ? Color.WHITE : new Color(35, 42, 58));
        button.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
    }
}
