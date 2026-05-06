package com.example;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;

public class SettingsGUI {

    private final JDialog dialog;
    private final PeerNode node;
    private final ClientGUI clientGUI;
    private final AppConfig config;
    private final JTextField myIdField;
    private final JTextField portField;
    private final JTextField bootstrapField;
    private final JTextField peerNameField;
    private final JTextField peerIpField;
    private final JTextField peerPortField;
    private final JTextArea peersArea;
    private final JTextArea ipsArea;
    private final JCheckBox showSystemLog;
    private final JCheckBox showRoute;
    private final JCheckBox showDeliveryStatus;
    private final JCheckBox discoveryLogs;
    private final JCheckBox pingLogs;
    private final JCheckBox routingLogs;
    private final JCheckBox allowRelay;
    private final JCheckBox offlineDeliveryEnabled;
    private final JCheckBox offlineSaveToDisk;
    private final JTextField offlineRetryIntervalField;
    private final JTextField offlineMaxRetryCountField;

    public SettingsGUI(JFrame owner, PeerNode node, ClientGUI clientGUI) {
        this.dialog = new JDialog(owner, "Settings", false);
        this.node = node;
        this.clientGUI = clientGUI;
        this.config = node.getConfig();
        this.myIdField = new JTextField(node.getMyId());
        this.portField = new JTextField(Integer.toString(node.getPort()));
        this.bootstrapField = new JTextField(config.bootstrapPeer);
        this.peerNameField = new JTextField();
        this.peerIpField = new JTextField();
        this.peerPortField = new JTextField();
        this.peersArea = new JTextArea(8, 28);
        this.ipsArea = new JTextArea(5, 28);
        this.showSystemLog = new JCheckBox("Show system log", config.showSystemLog);
        this.showRoute = new JCheckBox("Show route in chat", config.showRoute);
        this.showDeliveryStatus = new JCheckBox("Show delivery status", config.showDeliveryStatus);
        this.discoveryLogs = new JCheckBox("Enable peer discovery logs", config.discoveryLogs);
        this.pingLogs = new JCheckBox("Enable ping logs", config.pingLogs);
        this.routingLogs = new JCheckBox("Enable message routing logs", config.routingLogs);
        this.allowRelay = new JCheckBox("Allow message relay through this node", config.allowRelay);
        this.offlineDeliveryEnabled = new JCheckBox("Enable offline delivery", config.offlineDeliveryEnabled);
        this.offlineSaveToDisk = new JCheckBox("Save pending messages to disk", config.offlineSaveToDisk);
        this.offlineRetryIntervalField = new JTextField(Integer.toString(config.offlineRetryIntervalSeconds));
        this.offlineMaxRetryCountField = new JTextField(Integer.toString(config.offlineMaxRetryCount));

        createWindow();
    }

    public void show() {
        refreshPeers();
        dialog.setVisible(true);
    }

    private void createWindow() {
        peersArea.setEditable(false);
        ipsArea.setEditable(false);
        ipsArea.setText("Local IP: " + NetworkInfoUtil.getPreferredIp()
                + System.lineSeparator()
                + "VPN IP: " + NetworkInfoUtil.getVpnIpText()
                + System.lineSeparator()
                + NetworkInfoUtil.getAllIpsText());

        JPanel nodeFields = new JPanel(new GridLayout(5, 2, 8, 8));
        nodeFields.setBorder(BorderFactory.createTitledBorder("Node"));
        nodeFields.add(new JLabel("My ID"));
        nodeFields.add(myIdField);
        nodeFields.add(new JLabel("My Port"));
        nodeFields.add(portField);
        nodeFields.add(new JLabel("My IP"));
        nodeFields.add(new JLabel(resolveMyIpText()));
        nodeFields.add(new JLabel("Bootstrap peer (advanced)"));
        nodeFields.add(bootstrapField);
        JButton copyMyBootstrap = new JButton("Copy my bootstrap");
        nodeFields.add(new JLabel(""));
        nodeFields.add(copyMyBootstrap);

        JPanel simpleBootstrap = new JPanel(new GridLayout(4, 2, 8, 8));
        simpleBootstrap.setBorder(BorderFactory.createTitledBorder("Build bootstrap"));
        simpleBootstrap.add(new JLabel("Peer name"));
        simpleBootstrap.add(peerNameField);
        simpleBootstrap.add(new JLabel("Peer IP"));
        simpleBootstrap.add(peerIpField);
        simpleBootstrap.add(new JLabel("Peer port"));
        simpleBootstrap.add(peerPortField);
        JButton buildBootstrap = new JButton("Build bootstrap");
        simpleBootstrap.add(new JLabel(""));
        simpleBootstrap.add(buildBootstrap);

        JPanel debug = new JPanel(new GridLayout(7, 1, 4, 4));
        debug.setBorder(BorderFactory.createTitledBorder("Debug / Security"));
        debug.add(showSystemLog);
        debug.add(showRoute);
        debug.add(showDeliveryStatus);
        debug.add(discoveryLogs);
        debug.add(pingLogs);
        debug.add(routingLogs);
        debug.add(allowRelay);

        JPanel offline = new JPanel(new GridLayout(4, 2, 8, 8));
        offline.setBorder(BorderFactory.createTitledBorder("Offline delivery"));
        offline.add(offlineDeliveryEnabled);
        offline.add(offlineSaveToDisk);
        offline.add(new JLabel("Retry interval seconds"));
        offline.add(offlineRetryIntervalField);
        offline.add(new JLabel("Max retry count"));
        offline.add(offlineMaxRetryCountField);
        JButton retryNow = new JButton("Retry pending now");
        offline.add(new JLabel(""));
        offline.add(retryNow);

        JPanel top = new JPanel(new GridLayout(2, 2, 8, 8));
        top.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        top.add(nodeFields);
        top.add(simpleBootstrap);
        top.add(debug);
        top.add(offline);

        JPanel info = new JPanel(new GridLayout(1, 2, 8, 0));
        info.setBorder(BorderFactory.createEmptyBorder(0, 8, 8, 8));
        info.add(new JScrollPane(ipsArea));
        info.add(new JScrollPane(peersArea));

        JButton save = new JButton("Save");
        JButton apply = new JButton("Restart node / Apply settings");
        JButton check = new JButton("Check bootstrap");
        JButton discover = new JButton("Discover peers");

        JPanel buttons = new JPanel(new GridLayout(1, 4, 8, 8));
        buttons.setBorder(BorderFactory.createEmptyBorder(0, 8, 8, 8));
        buttons.add(save);
        buttons.add(apply);
        buttons.add(check);
        buttons.add(discover);

        JPanel root = new JPanel(new BorderLayout());
        root.add(top, BorderLayout.NORTH);
        root.add(info, BorderLayout.CENTER);
        root.add(buttons, BorderLayout.SOUTH);

        dialog.setContentPane(root);
        dialog.setSize(new Dimension(980, 520));
        dialog.setLocationRelativeTo(dialog.getOwner());

        copyMyBootstrap.addActionListener(e -> copyMyBootstrap());
        buildBootstrap.addActionListener(e -> buildBootstrap());
        save.addActionListener(e -> saveSettings(true));
        apply.addActionListener(e -> applySettings());
        check.addActionListener(e -> checkBootstrap());
        discover.addActionListener(e -> discoverPeers());
        retryNow.addActionListener(e -> {
            saveSettings(false);
            node.retryPendingNow();
            JOptionPane.showMessageDialog(dialog, "Retry started for online peers.");
        });
    }

    private void buildBootstrap() {
        String name = peerNameField.getText().trim();
        String ip = peerIpField.getText().trim();
        String port = peerPortField.getText().trim();

        if (name.isEmpty() || ip.isEmpty() || port.isEmpty()) {
            JOptionPane.showMessageDialog(dialog, "Peer name, IP and port are required.");
            return;
        }

        try {
            Integer.parseInt(port);
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(dialog, "Peer port must be a number.");
            return;
        }

        bootstrapField.setText(name + ":" + ip + ":" + port);
    }

    private void copyMyBootstrap() {
        String myId = myIdField.getText().trim();
        String myPort = portField.getText().trim();
        String myIp = resolveMyIp();

        if (myId.isEmpty()) {
            JOptionPane.showMessageDialog(dialog, "My ID must not be empty.");
            return;
        }

        try {
            Integer.parseInt(myPort);
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(dialog, "My Port must be a number.");
            return;
        }

        if (myIp == null || myIp.isBlank()) {
            JOptionPane.showMessageDialog(dialog, "Could not find local IP address.");
            return;
        }

        String bootstrap = myId + ":" + myIp + ":" + myPort;
        StringSelection selection = new StringSelection(bootstrap);
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(selection, null);
        JOptionPane.showMessageDialog(dialog, "Bootstrap copied:\n" + bootstrap);
    }

    private String resolveMyIpText() {
        String ip = resolveMyIp();
        return ip == null || ip.isBlank() ? "not found" : ip;
    }

    private String resolveMyIp() {
        String preferred = NetworkInfoUtil.getPreferredIp();

        if (preferred != null && !preferred.isBlank() && !"127.0.0.1".equals(preferred)) {
            return preferred;
        }

        return null;
    }

    private void saveSettings(boolean showMessage) {
        if (!validateFields()) {
            return;
        }

        copyFieldsToConfig();
        config.save();
        node.applyOfflineSettings();
        clientGUI.refreshConfigControls();

        if (showMessage) {
            JOptionPane.showMessageDialog(dialog, "Settings saved.");
        }
    }

    private void applySettings() {
        if (!validateFields()) {
            return;
        }

        copyFieldsToConfig();
        config.save();
        node.applyOfflineSettings();
        clientGUI.refreshConfigControls();
        clientGUI.refreshPeers();

        if (!myIdField.getText().trim().equals(node.getMyId())
                || Integer.parseInt(portField.getText().trim()) != node.getPort()) {
            JOptionPane.showMessageDialog(
                    dialog,
                    "My ID/Port saved. Restart the app to change this running node identity.");
            return;
        }

        discoverPeers();
    }

    private void checkBootstrap() {
        PeerAddress peer = parseBootstrap();

        if (peer == null) {
            return;
        }

        if (node.checkBootstrap(peer)) {
            JOptionPane.showMessageDialog(dialog, "Contact OK.");
        } else {
            JOptionPane.showMessageDialog(dialog, "No contact.");
        }
    }

    private void discoverPeers() {
        PeerAddress peer = parseBootstrap();

        if (peer == null) {
            return;
        }

        copyFieldsToConfig();
        config.save();

        if (node.discoverPeer(peer)) {
            refreshPeers();
            clientGUI.refreshPeers();
            JOptionPane.showMessageDialog(dialog, "Discovery started.");
        } else {
            JOptionPane.showMessageDialog(dialog, "No contact.");
        }
    }

    private PeerAddress parseBootstrap() {
        String value = bootstrapField.getText().trim();

        if (value.isEmpty()) {
            JOptionPane.showMessageDialog(dialog, "Enter Bootstrap peer as hostId:ip:port.");
            return null;
        }

        PeerAddress peer = Main.parsePeer(value);

        if (peer == null) {
            JOptionPane.showMessageDialog(dialog, "Invalid Bootstrap peer:\n" + value);
            return null;
        }

        return peer;
    }

    private boolean validateFields() {
        if (myIdField.getText().trim().isEmpty()) {
            JOptionPane.showMessageDialog(dialog, "My ID must not be empty.");
            return false;
        }

        try {
            int port = Integer.parseInt(portField.getText().trim());

            if (port < 1 || port > 65535) {
                JOptionPane.showMessageDialog(dialog, "Port must be between 1 and 65535.");
                return false;
            }
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(dialog, "Port must be a number.");
            return false;
        }

        try {
            int interval = Integer.parseInt(offlineRetryIntervalField.getText().trim());

            if (interval < 1) {
                JOptionPane.showMessageDialog(dialog, "Retry interval must be at least 1 second.");
                return false;
            }
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(dialog, "Retry interval must be a number.");
            return false;
        }

        try {
            int maxRetry = Integer.parseInt(offlineMaxRetryCountField.getText().trim());

            if (maxRetry < 0) {
                JOptionPane.showMessageDialog(dialog, "Max retry count must be 0 or greater.");
                return false;
            }
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(dialog, "Max retry count must be a number.");
            return false;
        }

        return true;
    }

    private void copyFieldsToConfig() {
        config.myId = myIdField.getText().trim();
        config.myPort = Integer.parseInt(portField.getText().trim());
        config.bootstrapPeer = bootstrapField.getText().trim();
        config.showSystemLog = showSystemLog.isSelected();
        config.showRoute = showRoute.isSelected();
        config.showDeliveryStatus = showDeliveryStatus.isSelected();
        config.discoveryLogs = discoveryLogs.isSelected();
        config.pingLogs = pingLogs.isSelected();
        config.routingLogs = routingLogs.isSelected();
        config.allowRelay = allowRelay.isSelected();
        config.offlineDeliveryEnabled = offlineDeliveryEnabled.isSelected();
        config.offlineSaveToDisk = offlineSaveToDisk.isSelected();
        config.offlineRetryIntervalSeconds = Integer.parseInt(offlineRetryIntervalField.getText().trim());
        config.offlineMaxRetryCount = Integer.parseInt(offlineMaxRetryCountField.getText().trim());
    }

    private void refreshPeers() {
        StringBuilder builder = new StringBuilder("Known peers");
        builder.append(System.lineSeparator());

        if (node.getPeerStatusTracker().getAll().isEmpty()) {
            builder.append("No known peers");
        } else {
            for (PeerStatus status : node.getPeerStatusTracker().getAll()) {
                builder.append(status.label()).append(System.lineSeparator());
            }
        }

        builder.append(System.lineSeparator())
                .append("Pending messages: ")
                .append(node.getPendingMessageQueue().getAll().size());

        peersArea.setText(builder.toString());
    }
}
